/* SPDX-License-Identifier: GPL-3.0-or-later */
#include "iq_ddc.h"
#include "iq_source.h"
#include <android/log.h>
#include <jni.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>

#define TAG "QSO2GoUsb"
#define JNI_METHOD(name) Java_com_drummonds_qso2go_UsbSdrNative_##name
#define HANDLE(value) ((receiver *)(uintptr_t)(value))

typedef struct {
    iq_source *source;
    iq_ddc *ddc;
    pthread_mutex_t control, dsp;
    double shift;
    JavaVM *vm;
    pthread_key_t attachment;
    jobject sink;
    jmethodID audio, stopped;
    int16_t pcm[2048];
} receiver;

static pthread_mutex_t error_lock = PTHREAD_MUTEX_INITIALIZER;
static char last_error[256];

static jlong open_error(const char *message)
{
    pthread_mutex_lock(&error_lock);
    snprintf(last_error, sizeof last_error, "%s", message);
    pthread_mutex_unlock(&error_lock);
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
    if (kind == 1)
        return open_error("SDRplay is not built yet");
    if (kind != 0)
        return open_error("Unknown USB SDR type");

    char error[sizeof last_error];
    iq_source *source = rtlsdr_source_open_fd(fd, error, sizeof error);
    if (!source)
        return open_error(error);
    receiver *r = calloc(1, sizeof *r);
    if (!r || (*env)->GetJavaVM(env, &r->vm) != JNI_OK ||
        pthread_mutex_init(&r->control, NULL))
        goto fail;
    if (pthread_mutex_init(&r->dsp, NULL))
        goto destroy_control;
    if (pthread_key_create(&r->attachment, detach))
        goto destroy_dsp;
    r->source = source;
    return (jlong)(uintptr_t)r;

destroy_dsp:
    pthread_mutex_destroy(&r->dsp);
destroy_control:
    pthread_mutex_destroy(&r->control);
fail:
    source->ops->close(source);
    free(r);
    return open_error("Cannot initialize USB SDR receiver");
}

JNIEXPORT jstring JNICALL JNI_METHOD(deviceName)(JNIEnv *env, jobject thiz, jlong handle)
{
    if (!handle) return (*env)->NewStringUTF(env, "");
    iq_source *s = HANDLE(handle)->source;
    return (*env)->NewStringUTF(env, s->ops->name(s));
}

JNIEXPORT jintArray JNICALL JNI_METHOD(tunerGains)(JNIEnv *env, jobject thiz, jlong handle)
{
    jint gains[64];
    int n = 0;
    if (handle) {
        iq_source *s = HANDLE(handle)->source;
        n = s->ops->gains(s, gains, sizeof gains / sizeof gains[0]);
    }
    jintArray array = (*env)->NewIntArray(env, n);
    if (array && n)
        (*env)->SetIntArrayRegion(env, array, 0, n, gains);
    return array;
}

JNIEXPORT jint JNICALL JNI_METHOD(configure)(JNIEnv *env, jobject thiz, jlong handle,
        jint gain, jint ppm, jboolean bias, jint direct, jint antenna)
{
    receiver *r = HANDLE(handle);
    if (!r) return -1;
    pthread_mutex_lock(&r->control);
    int rc = r->source->ops->configure(r->source, gain, ppm, bias, direct, antenna);
    pthread_mutex_unlock(&r->control);
    return rc;
}

JNIEXPORT jint JNICALL JNI_METHOD(tune)(JNIEnv *env, jobject thiz, jlong handle,
                                        jlong center, jdouble shift)
{
    receiver *r = HANDLE(handle);
    if (!r) return -1;
    pthread_mutex_lock(&r->control);
    // A synchronous USB control transfer may itself dispatch a read callback.
    int rc = r->source->ops->set_center(r->source, center < 0 ? 0 : (uint64_t)center);
    if (rc == 0) {
        pthread_mutex_lock(&r->dsp);
        r->shift = shift;
        if (r->ddc)
            iq_ddc_set_shift(r->ddc, shift);
        pthread_mutex_unlock(&r->dsp);
    }
    pthread_mutex_unlock(&r->control);
    return rc;
}

static void clear_exception(JNIEnv *env)
{
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        __android_log_print(ANDROID_LOG_WARN, TAG, "USB SDR callback failed");
    }
}

static void on_iq(void *user, const float *iq, size_t count)
{
    receiver *r = user;
    // Even the lowest supported rate decimates by two or more.
    size_t cap = sizeof r->pcm / sizeof r->pcm[0];
    size_t limit = cap * (r->source->ops->sample_rate(r->source) / 12000);
    while (count) {
        size_t chunk = count < limit ? count : limit;
        pthread_mutex_lock(&r->dsp);
        size_t n = iq_ddc_process(r->ddc, iq, chunk, r->pcm, cap);
        pthread_mutex_unlock(&r->dsp);
        iq += 2 * chunk;
        count -= chunk;
        if (!n) continue;

        JNIEnv *env = callback_env(r);
        if (!env) return;
        jshortArray pcm = (*env)->NewShortArray(env, (jsize)n);
        if (pcm) {
            (*env)->SetShortArrayRegion(env, pcm, 0, (jsize)n, r->pcm);
            if (!(*env)->ExceptionCheck(env))
                (*env)->CallVoidMethod(env, r->sink, r->audio, pcm);
            (*env)->DeleteLocalRef(env, pcm);
        }
        clear_exception(env);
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
    receiver *r = HANDLE(handle);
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
    return rc;
}

JNIEXPORT void JNICALL JNI_METHOD(stop)(JNIEnv *env, jobject thiz, jlong handle)
{
    receiver *r = HANDLE(handle);
    if (!r) return;
    pthread_mutex_lock(&r->control);
    r->source->ops->stop(r->source);
    release_stream(env, r);
    pthread_mutex_unlock(&r->control);
}

JNIEXPORT void JNICALL JNI_METHOD(close)(JNIEnv *env, jobject thiz, jlong handle)
{
    receiver *r = HANDLE(handle);
    if (!r) return;
    pthread_mutex_lock(&r->control);
    r->source->ops->close(r->source);
    release_stream(env, r);
    pthread_mutex_unlock(&r->control);
    pthread_key_delete(r->attachment);
    pthread_mutex_destroy(&r->dsp);
    pthread_mutex_destroy(&r->control);
    free(r);
}
