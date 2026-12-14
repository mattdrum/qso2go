#include <jni.h>
#include <stdlib.h>

#include "textmode_decoder.h"

int qso2go_decode_ft8_wav(const char* path, char* out, int out_len);
int qso2go_decode_ft4_wav(const char* path, char* out, int out_len);
const char* qso2go_ft4_last_details(void);
double qso2go_ft8_last_median_dt(void);
int qso2go_ft8_last_dt_count(void);
int qso2go_decode_js8_wav(const char* path, char* out, int out_len);
int qso2go_decode_js8_wav_speed(const char* path, int speed, char* out, int out_len);
int qso2go_decode_js8_wav_all(const char* path, char* out, int out_len);
extern int qso2go_js8_last_stats(char* out, int out_len);

JNIEXPORT jstring JNICALL
Java_com_drummonds_qso2go_Js8Bridge_decodeWavAllNative(JNIEnv* env, jobject object, jstring path)
{
    (void)object;
    if (path == NULL) return (*env)->NewStringUTF(env, "wav error: null path");
    const char* cpath = (*env)->GetStringUTFChars(env, path, NULL);
    if (cpath == NULL) return NULL;
    char out[8192];
    qso2go_decode_js8_wav_all(cpath, out, sizeof(out));
    (*env)->ReleaseStringUTFChars(env, path, cpath);
    return (*env)->NewStringUTF(env, out);
}

JNIEXPORT jstring JNICALL
Java_com_drummonds_qso2go_Js8Bridge_decodeWavNative(JNIEnv* env, jobject object, jstring path, jint speed)
{
    (void)object;
    if (path == NULL) return (*env)->NewStringUTF(env, "wav error: null path");
    const char* cpath = (*env)->GetStringUTFChars(env, path, NULL);
    if (cpath == NULL) return NULL;
    char out[16384];
    qso2go_decode_js8_wav_speed(cpath, speed, out, sizeof(out));
    (*env)->ReleaseStringUTFChars(env, path, cpath);
    return (*env)->NewStringUTF(env, out);
}

JNIEXPORT jstring JNICALL
Java_com_drummonds_qso2go_Js8Bridge_lastStatsNative(JNIEnv* env, jobject object)
{
    (void)object;
    char out[256];
    qso2go_js8_last_stats(out, sizeof(out));
    return (*env)->NewStringUTF(env, out);
}

JNIEXPORT jstring JNICALL
Java_com_drummonds_qso2go_Ft8Bridge_decodeWav(JNIEnv* env, jclass clazz, jstring path)
{
    (void)clazz;
    if (path == NULL) return (*env)->NewStringUTF(env, "wav error: null path");
    const char* cpath = (*env)->GetStringUTFChars(env, path, NULL);
    if (cpath == NULL) return NULL;
    const int out_len = 16384;
    char* out = malloc(out_len);
    if (out == NULL) {
        (*env)->ReleaseStringUTFChars(env, path, cpath);
        return (*env)->NewStringUTF(env, "wav error: out of memory");
    }
    qso2go_decode_ft8_wav(cpath, out, out_len);
    (*env)->ReleaseStringUTFChars(env, path, cpath);
    jstring result = (*env)->NewStringUTF(env, out);
    free(out);
    return result;
}

JNIEXPORT jstring JNICALL
Java_com_drummonds_qso2go_Ft4Bridge_decodeWav(JNIEnv* env, jobject object, jstring path)
{
    (void)object;
    if (path == NULL) return (*env)->NewStringUTF(env, "wav error: null path");
    const char* cpath = (*env)->GetStringUTFChars(env, path, NULL);
    if (cpath == NULL) return NULL;
    char out[8192];
    qso2go_decode_ft4_wav(cpath, out, sizeof(out));
    (*env)->ReleaseStringUTFChars(env, path, cpath);
    return (*env)->NewStringUTF(env, out);
}

JNIEXPORT jstring JNICALL
Java_com_drummonds_qso2go_Ft4Bridge_lastDetails(JNIEnv* env, jobject object)
{
    (void)object;
    return (*env)->NewStringUTF(env, qso2go_ft4_last_details());
}

JNIEXPORT jdouble JNICALL
Java_com_drummonds_qso2go_Ft8Bridge_lastMedianDt(JNIEnv* env, jobject object)
{
    (void)env;
    (void)object;
    return qso2go_ft8_last_median_dt();
}

JNIEXPORT jint JNICALL
Java_com_drummonds_qso2go_Ft8Bridge_lastDtCount(JNIEnv* env, jobject object)
{
    (void)env;
    (void)object;
    return qso2go_ft8_last_dt_count();
}

static q2g_textdec* text_decoder(jlong handle)
{
    return (q2g_textdec*)(intptr_t)handle;
}

JNIEXPORT jlong JNICALL
Java_com_drummonds_qso2go_TextModeBridge_create(JNIEnv* env, jobject object, jint mode, jint sampleRate, jdouble carrierHz)
{
    (void)env;
    (void)object;
    return (jlong)(intptr_t)q2g_textdec_create(mode, sampleRate, carrierHz);
}

JNIEXPORT void JNICALL
Java_com_drummonds_qso2go_TextModeBridge_destroy(JNIEnv* env, jobject object, jlong handle)
{
    (void)env;
    (void)object;
    q2g_textdec_destroy(text_decoder(handle));
}

JNIEXPORT void JNICALL
Java_com_drummonds_qso2go_TextModeBridge_setCarrier(JNIEnv* env, jobject object, jlong handle, jdouble hz)
{
    (void)env;
    (void)object;
    q2g_textdec_set_carrier(text_decoder(handle), hz);
}

JNIEXPORT void JNICALL
Java_com_drummonds_qso2go_TextModeBridge_setAfc(JNIEnv* env, jobject object, jlong handle, jboolean on)
{
    (void)env;
    (void)object;
    q2g_textdec_set_afc(text_decoder(handle), on);
}

JNIEXPORT void JNICALL
Java_com_drummonds_qso2go_TextModeBridge_setPassband(JNIEnv* env, jobject object, jlong handle, jdouble lo, jdouble hi)
{
    (void)env;
    (void)object;
    q2g_textdec_set_passband(text_decoder(handle), lo, hi);
}

JNIEXPORT void JNICALL
Java_com_drummonds_qso2go_TextModeBridge_setSquelch(JNIEnv* env, jobject object, jlong handle, jboolean on)
{
    (void)env;
    (void)object;
    q2g_textdec_set_squelch(text_decoder(handle), on);
}

JNIEXPORT jdouble JNICALL
Java_com_drummonds_qso2go_TextModeBridge_carrier(JNIEnv* env, jobject object, jlong handle)
{
    (void)env;
    (void)object;
    return q2g_textdec_carrier(text_decoder(handle));
}

JNIEXPORT jdouble JNICALL
Java_com_drummonds_qso2go_TextModeBridge_wpm(JNIEnv* env, jobject object, jlong handle)
{
    (void)env;
    (void)object;
    return q2g_textdec_wpm(text_decoder(handle));
}

JNIEXPORT jdouble JNICALL
Java_com_drummonds_qso2go_TextModeBridge_snrDb(JNIEnv* env, jobject object, jlong handle)
{
    (void)env;
    (void)object;
    return q2g_textdec_snr_db(text_decoder(handle));
}

JNIEXPORT jboolean JNICALL
Java_com_drummonds_qso2go_TextModeBridge_dcd(JNIEnv* env, jobject object, jlong handle)
{
    (void)env;
    (void)object;
    return q2g_textdec_dcd(text_decoder(handle)) != 0;
}

static jint text_sample_count(JNIEnv* env, jshortArray pcm, jint n)
{
    if (!pcm || n <= 0) return 0;
    const jsize length = (*env)->GetArrayLength(env, pcm);
    return n < length ? n : length;
}

JNIEXPORT jstring JNICALL
Java_com_drummonds_qso2go_TextModeBridge_process(JNIEnv* env, jobject object, jlong handle,
                                               jshortArray pcm, jint n)
{
    (void)object;
    n = text_sample_count(env, pcm, n);
    jshort* samples = n ? (*env)->GetShortArrayElements(env, pcm, NULL) : NULL;
    if (n && !samples) return NULL;

    // Even the highest supported baud produces several samples per output
    // byte. The fixed headroom covers replay after carrier acquisition.
    const int out_len = n / 16 + 1024;
    char* out = malloc((size_t)out_len);
    if (out) q2g_textdec_process(text_decoder(handle), samples, n, out, out_len);
    if (samples) (*env)->ReleaseShortArrayElements(env, pcm, samples, JNI_ABORT);
    if (!out) {
        jclass oom = (*env)->FindClass(env, "java/lang/OutOfMemoryError");
        if (oom) (*env)->ThrowNew(env, oom, "text decoder output buffer");
        return NULL;
    }
    jstring result = (*env)->NewStringUTF(env, out);
    free(out);
    return result;
}

JNIEXPORT jdouble JNICALL
Java_com_drummonds_qso2go_TextModeBridge_peakPick(JNIEnv* env, jobject object, jshortArray pcm,
                                                jint n, jint sampleRate, jdouble lo, jdouble hi)
{
    (void)object;
    n = text_sample_count(env, pcm, n);
    if (n == 0) return -1;
    jshort* samples = (*env)->GetShortArrayElements(env, pcm, NULL);
    if (!samples) return -1;
    const double peak = q2g_peak_pick(samples, n, sampleRate, lo, hi);
    (*env)->ReleaseShortArrayElements(env, pcm, samples, JNI_ABORT);
    return peak;
}
