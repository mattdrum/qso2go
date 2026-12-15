/* SPDX-License-Identifier: GPL-3.0-or-later */
#include "iq_ddc.h"
#include "iq_correct.h"
#include "iq_source.h"
#include "iq_demod.h"
#include <math.h>
#include <android/log.h>
#include <jni.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>

#define TAG "QSO2GoUsb"
#define JNI_METHOD(name) Java_com_drummonds_qso2go_UsbSdrNative_##name

typedef struct {
    iq_source *source;
    iq_ddc *ddc;
    iq_correct correction;
    float corrected[2 * 32768];
    pthread_mutex_t control, dsp;
    double shift, offset;
    iq_demod *demod;
    int mode, bandwidth, pitch;
    jobject demod_sink;
    jmethodID demod_audio;
    int16_t demod_pcm[8192];
    JavaVM *vm;
    pthread_key_t attachment;
    jobject sink;
    jmethodID audio, stopped;
    int16_t pcm[2048];
} receiver;

// Android heap pointers may carry a top-byte tag. Drop the always-zero
// alignment bit to keep successful handles positive without losing that tag.
static receiver *from_handle(jlong value)
{
    return value > 0 ? (receiver *)((uintptr_t)value << 1) : NULL;
}

static pthread_mutex_t error_lock = PTHREAD_MUTEX_INITIALIZER;
static char last_error[256];

static void store_error(const char *message)
{
    pthread_mutex_lock(&error_lock);
    snprintf(last_error, sizeof last_error, "%s", message);
    pthread_mutex_unlock(&error_lock);
}

static void log_step(enum iq_level level, const char *step, int rc)
{
    int priority = level == IQ_ERROR ? ANDROID_LOG_ERROR :
                   level == IQ_WARN ? ANDROID_LOG_WARN : ANDROID_LOG_INFO;
    __android_log_print(priority, TAG, "%s rc=%d", step, rc);
}

static jlong receiver_error(const char *message)
{
    store_error(message);
    __android_log_print(ANDROID_LOG_ERROR, TAG, "%s", message);
    return 0;
}

JNIEXPORT jstring JNICALL JNI_METHOD(lastError)(JNIEnv *env, jobject thiz)
{
    char message[sizeof last_error];
    pthread_mutex_lock(&error_lock);
    snprintf(message, sizeof message, "%s", last_error);
    pthread_mutex_unlock(&error_lock);
    return (*env)->NewStringUTF(env, message);
}

static void detach(void *value)
{
    JavaVM *vm = value;
    (*vm)->DetachCurrentThread(vm);
}

static JNIEnv *callback_env(receiver *r)
{
    JNIEnv *env = NULL;
    jint status = (*r->vm)->GetEnv(r->vm, (void **)&env, JNI_VERSION_1_6);
    if (status == JNI_OK)
        return env;
    if (status != JNI_EDETACHED ||
        (*r->vm)->AttachCurrentThread(r->vm, &env, NULL) != JNI_OK)
        return NULL;
    if (pthread_setspecific(r->attachment, r->vm)) {
        detach(r->vm);
        return NULL;
    }
    return env;
}

JNIEXPORT jlong JNICALL JNI_METHOD(open)(JNIEnv *env, jobject thiz, jint kind, jint fd)
{
    if (kind != 0 && kind != 1)
        return receiver_error("Unknown USB SDR type");

    char error[sizeof last_error];
    int reopen = 0;
    iq_source *source = kind == 1 ? mirisdr_source_open_fd(fd, &reopen, error, sizeof error)
                                  : rtlsdr_source_open_fd(fd, log_step, error, sizeof error);
    if (reopen) return -2;
    if (!source)
        return receiver_error(error);
    source->log_step = log_step;
    __android_log_print(ANDROID_LOG_INFO, TAG, "Opened %s", source->ops->name(source));
    receiver *r = calloc(1, sizeof *r);
    if (!r || (*env)->GetJavaVM(env, &r->vm) != JNI_OK ||
        pthread_mutex_init(&r->control, NULL))
        goto fail;
    if (pthread_mutex_init(&r->dsp, NULL))
        goto destroy_control;
    if (pthread_key_create(&r->attachment, detach))
        goto destroy_dsp;
    r->source = source;
    // Both tuners deliver complex zero-centred IQ vulnerable to images.
    iq_correct_init(&r->correction, source->ops->sample_rate(source), 1, 1);
    return (jlong)((uintptr_t)r >> 1);

destroy_dsp:
    pthread_mutex_destroy(&r->dsp);
destroy_control:
    pthread_mutex_destroy(&r->control);
fail:
    source->ops->close(source);
    free(r);
    return receiver_error("Cannot initialize USB SDR receiver");
}

JNIEXPORT jstring JNICALL JNI_METHOD(deviceName)(JNIEnv *env, jobject thiz, jlong handle)
{
    if (handle <= 0) return (*env)->NewStringUTF(env, "");
    iq_source *s = from_handle(handle)->source;
    return (*env)->NewStringUTF(env, s->ops->name(s));
}


JNIEXPORT jstring JNICALL JNI_METHOD(describe)(JNIEnv *env, jobject thiz, jlong handle)
{
    receiver *r = from_handle(handle);
    char json[8192];
    if (!r || iq_describe(r->source, json, sizeof json)) {
        receiver_error("USB SDR description unavailable");
        return (*env)->NewStringUTF(env, "{}");
    }
    return (*env)->NewStringUTF(env, json);
}

// The reader must be stopped. start() builds a fresh DDC. An optional
// demodulator may outlive stop(), so prepare its replacement before the write.
static int change_rate(receiver *r, int value)
{
    if (r->sink || (value != 1536000 && value != 3072000)) return -1;
    pthread_mutex_lock(&r->dsp);
    iq_demod *next = NULL;
    int rc = -1;
    if (r->demod) {
        next = iq_demod_create(value);
        if (iq_demod_set(next, r->mode, r->bandwidth, r->pitch, r->shift + r->offset))
            goto done;
    }
    rc = r->source->ops->set_option(r->source, "sampleRate", value);
    if (!rc) {
        iq_demod_destroy(r->demod);
        r->demod = next;
        next = NULL;
        iq_correct_init(&r->correction, value, r->correction.dc, r->correction.balance);
    }
done:
    iq_demod_destroy(next);
    pthread_mutex_unlock(&r->dsp);
    return rc;
}

JNIEXPORT jint JNICALL JNI_METHOD(setOption)(JNIEnv *env, jobject thiz, jlong handle,
                                              jstring name, jdouble value)
{
    receiver *r = from_handle(handle);
    if (!r || !name || !isfinite(value) || value < INT32_MIN || value > INT32_MAX ||
        value != trunc(value)) {
        receiver_error("Invalid USB SDR option");
        return -1;
    }
    const char *key = (*env)->GetStringUTFChars(env, name, NULL);
    if (!key) return -1;
    pthread_mutex_lock(&r->control);
    int rc = !strcmp(key, "sampleRate") ? change_rate(r, (int)value) :
        r->source->ops->set_option(r->source, key, (int)value);
    if (rc) {
        char message[160];
        snprintf(message, sizeof message, "Unsupported or failed USB SDR option %.96s rc=%d", key, rc);
        receiver_error(message);
    } else store_error("");
    pthread_mutex_unlock(&r->control);
    (*env)->ReleaseStringUTFChars(env, name, key);
    return rc > 0 ? -1 : rc;
}
JNIEXPORT jintArray JNICALL JNI_METHOD(tunerGains)(JNIEnv *env, jobject thiz, jlong handle)
{
    jint gains[160];
    int n = 0;
    if (handle > 0) {
        iq_source *s = from_handle(handle)->source;
        n = s->ops->gains(s, gains, sizeof gains / sizeof gains[0]);
    }
    jintArray array = (*env)->NewIntArray(env, n);
    if (array && n)
        (*env)->SetIntArrayRegion(env, array, 0, n, gains);
    return array;
}

JNIEXPORT jobjectArray JNICALL JNI_METHOD(antennas)(JNIEnv *env, jobject thiz, jlong handle)
{
    iq_source *s = handle > 0 ? from_handle(handle)->source : NULL;
    int count = 0;
    if (s && s->ops->antenna)
        while (s->ops->antenna(s, count)) ++count;
    jclass cls = (*env)->FindClass(env, "java/lang/String");
    if (!cls) return NULL;
    jobjectArray array = (*env)->NewObjectArray(env, count, cls, NULL);
    for (int i = 0; array && i < count; ++i) {
        jstring name = (*env)->NewStringUTF(env, s->ops->antenna(s, i));
        if (!name) return NULL;
        (*env)->SetObjectArrayElement(env, array, i, name);
        (*env)->DeleteLocalRef(env, name);
        if ((*env)->ExceptionCheck(env)) return NULL;
    }
    return array;
}

JNIEXPORT jint JNICALL JNI_METHOD(configure)(JNIEnv *env, jobject thiz, jlong handle,
        jint gain, jint ppm, jboolean bias, jint direct, jint antenna)
{
    receiver *r = from_handle(handle);
    if (!r) {
        receiver_error("Invalid USB SDR handle rc=-1");
        return -1;
    }
    pthread_mutex_lock(&r->control);
    iq_source *s = r->source;
    int rc = s->ops->configure(s, gain, ppm, bias, direct, antenna);
    store_error(rc < 0 ? s->last_error : s->warnings);
    pthread_mutex_unlock(&r->control);
    return rc;
}

JNIEXPORT jint JNICALL JNI_METHOD(setCorrection)(JNIEnv *env, jobject thiz, jlong handle,
        jboolean dcRemoval, jboolean iqBalance)
{
    receiver *r = from_handle(handle);
    if (!r) return -1;
    pthread_mutex_lock(&r->dsp);
    iq_correct_init(&r->correction, r->source->ops->sample_rate(r->source), dcRemoval, iqBalance);
    pthread_mutex_unlock(&r->dsp);
    return 0;
}

JNIEXPORT jint JNICALL JNI_METHOD(tune)(JNIEnv *env, jobject thiz, jlong handle,
                                        jlong center, jdouble shift)
{
    receiver *r = from_handle(handle);
    if (!r) return -1;
    pthread_mutex_lock(&r->control);
    // A synchronous USB control transfer may itself dispatch a read callback.
    int rc = r->source->ops->set_center(r->source, center < 0 ? 0 : (uint64_t)center);
    if (rc == 0) {
        pthread_mutex_lock(&r->dsp);
        iq_correct_init(&r->correction, r->source->ops->sample_rate(r->source),
                        r->correction.dc, r->correction.balance);
        r->shift = shift;
        if (r->ddc)
            iq_ddc_set_shift(r->ddc, shift);
        if (r->demod)
            iq_demod_set(r->demod, r->mode, r->bandwidth, r->pitch, shift + r->offset);
        pthread_mutex_unlock(&r->dsp);
    }
    pthread_mutex_unlock(&r->control);
    if (rc < 0) receiver_error("USB SDR tuning failed");
    return rc;
}

static void clear_exception(JNIEnv *env)
{
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        __android_log_print(ANDROID_LOG_WARN, TAG, "USB SDR callback failed");
    }
}

JNIEXPORT jint JNICALL JNI_METHOD(setDemod)(JNIEnv *env, jobject thiz, jlong handle,
        jint mode, jint bandwidth, jint pitch, jdouble offset)
{
    receiver *r = from_handle(handle);
    if (!r || mode < -1 || mode > IQ_DEMOD_CW || !isfinite(offset)) return -1;
    pthread_mutex_lock(&r->dsp);
    int rc = 0;
    if (mode == -1) {
        iq_demod_destroy(r->demod);
        r->demod = NULL;
    } else {
        iq_demod *d = r->demod;
        if (!d) d = iq_demod_create(r->source->ops->sample_rate(r->source));
        rc = iq_demod_set(d, mode, bandwidth, pitch, r->shift + offset);
        if (!rc) {
            r->demod = d;
            r->mode = mode;
            r->bandwidth = bandwidth;
            r->pitch = pitch;
            r->offset = offset;
        } else if (!r->demod) {
            iq_demod_destroy(d);
        }
    }
    pthread_mutex_unlock(&r->dsp);
    return rc;
}

JNIEXPORT jint JNICALL JNI_METHOD(setDemodSink)(JNIEnv *env, jobject thiz, jlong handle,
                                               jobject sink)
{
    receiver *r = from_handle(handle);
    if (!r) return -1;
    jmethodID method = NULL;
    jobject ref = NULL;
    if (sink) {
        jclass cls = (*env)->GetObjectClass(env, sink);
        if (cls) method = (*env)->GetMethodID(env, cls, "onDemodAudio", "([S)V");
        if (method) ref = (*env)->NewGlobalRef(env, sink);
        if (!ref) {
            clear_exception(env);
            return -1;
        }
    }
    pthread_mutex_lock(&r->dsp);
    if (r->demod_sink) (*env)->DeleteGlobalRef(env, r->demod_sink);
    r->demod_sink = ref;
    r->demod_audio = method;
    pthread_mutex_unlock(&r->dsp);
    return 0;
}

static void send_audio(JNIEnv *env, jobject sink, jmethodID method, int16_t *samples, jsize n)
{
    jshortArray pcm = (*env)->NewShortArray(env, n);
    if (pcm) {
        (*env)->SetShortArrayRegion(env, pcm, 0, n, samples);
        if (!(*env)->ExceptionCheck(env))
            (*env)->CallVoidMethod(env, sink, method, pcm);
        (*env)->DeleteLocalRef(env, pcm);
    }
    clear_exception(env);
}

static void on_iq(void *user, const float *iq, size_t count)
{
    receiver *r = user;
    size_t cap = sizeof r->pcm / sizeof r->pcm[0];
    size_t limit = cap * (r->source->ops->sample_rate(r->source) / 12000);
    size_t room = sizeof r->corrected / (2 * sizeof(float));
    if (limit > room) limit = room;
    JNIEnv *env = callback_env(r);
    if (!env) return;
    while (count) {
        size_t chunk = count < limit ? count : limit;
        size_t m = 0;
        jobject sink = NULL;
        jmethodID method = NULL;
        pthread_mutex_lock(&r->dsp);
        iq_correct_process(&r->correction, iq, r->corrected, chunk);
        size_t n = iq_ddc_process(r->ddc, r->corrected, chunk, r->pcm, cap);
        if (r->demod && r->demod_sink) {
            m = iq_demod_process(r->demod, r->corrected, chunk, r->demod_pcm, 4 * cap);
            // Keep the callback target alive across a concurrent sink change.
            sink = (*env)->NewLocalRef(env, r->demod_sink);
            method = r->demod_audio;
            if (!sink) clear_exception(env);
        }
        pthread_mutex_unlock(&r->dsp);
        if (n) send_audio(env, r->sink, r->audio, r->pcm, n);
        if (sink) {
            if (m) send_audio(env, sink, method, r->demod_pcm, m);
            (*env)->DeleteLocalRef(env, sink);
        }
        iq += 2 * chunk;
        count -= chunk;
    }
}

static void on_stopped(void *user, const char *reason)
{
    receiver *r = user;
    JNIEnv *env = callback_env(r);
    if (!env) return;
    jstring message = (*env)->NewStringUTF(env, reason);
    if (message) {
        (*env)->CallVoidMethod(env, r->sink, r->stopped, message);
        (*env)->DeleteLocalRef(env, message);
    }
    clear_exception(env);
}

// The control mutex serializes stream lifetime. Only free state after joining.
static void release_stream(JNIEnv *env, receiver *r)
{
    if (r->sink)
        (*env)->DeleteGlobalRef(env, r->sink);
    r->sink = NULL;
    iq_ddc_destroy(r->ddc);
    r->ddc = NULL;
}

JNIEXPORT jint JNICALL JNI_METHOD(start)(JNIEnv *env, jobject thiz, jlong handle, jobject sink)
{
    receiver *r = from_handle(handle);
    if (!r || !sink) return -1;
    pthread_mutex_lock(&r->control);
    int rc = -1;
    if (r->sink) goto done;
    jclass cls = (*env)->GetObjectClass(env, sink);
    if (!cls) goto done;
    r->audio = (*env)->GetMethodID(env, cls, "onAudio", "([S)V");
    if (r->audio)
        r->stopped = (*env)->GetMethodID(env, cls, "onStopped", "(Ljava/lang/String;)V");
    (*env)->DeleteLocalRef(env, cls);
    if (!r->audio || !r->stopped) goto done;
    r->sink = (*env)->NewGlobalRef(env, sink);
    if (!r->sink) goto done;
    iq_source *s = r->source;
    r->ddc = iq_ddc_create(s->ops->sample_rate(s), r->shift);
    if (r->ddc)
        rc = s->ops->start(s, on_iq, on_stopped, r);
    if (rc)
        release_stream(env, r);
done:
    clear_exception(env);
    pthread_mutex_unlock(&r->control);
    if (rc < 0) receiver_error("USB SDR stream could not start");
    return rc;
}

JNIEXPORT void JNICALL JNI_METHOD(stop)(JNIEnv *env, jobject thiz, jlong handle)
{
    receiver *r = from_handle(handle);
    if (!r) return;
    pthread_mutex_lock(&r->control);
    r->source->ops->stop(r->source);
    release_stream(env, r);
    pthread_mutex_unlock(&r->control);
}

JNIEXPORT void JNICALL JNI_METHOD(close)(JNIEnv *env, jobject thiz, jlong handle)
{
    receiver *r = from_handle(handle);
    if (!r) return;
    pthread_mutex_lock(&r->control);
    r->source->ops->close(r->source);
    release_stream(env, r);
    pthread_mutex_unlock(&r->control);
    if (r->demod_sink) (*env)->DeleteGlobalRef(env, r->demod_sink);
    iq_demod_destroy(r->demod);
    pthread_key_delete(r->attachment);
    pthread_mutex_destroy(&r->dsp);
    pthread_mutex_destroy(&r->control);
    free(r);
}
