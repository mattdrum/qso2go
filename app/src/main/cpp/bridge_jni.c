#include <jni.h>
#include <stdlib.h>

int qso2go_decode_ft8_wav(const char* path, char* out, int out_len);
double qso2go_ft8_last_median_dt(void);
int qso2go_ft8_last_dt_count(void);
int qso2go_decode_js8_wav(const char* path, char* out, int out_len);
int qso2go_decode_js8_wav_speed(const char* path, int speed, char* out, int out_len);
int qso2go_decode_js8_wav_all(const char* path, char* out, int out_len);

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
