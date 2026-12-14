#include <jni.h>
#include <stdlib.h>

int qrg_decode_ft8_wav(const char* path, char* out, int out_len);
int qrg_decode_js8_wav(const char* path, char* out, int out_len);
int qrg_decode_js8_wav_speed(const char* path, int speed, char* out, int out_len);
int qrg_decode_js8_wav_all(const char* path, char* out, int out_len);

JNIEXPORT jstring JNICALL
Java_com_drummonds_qrg_Js8Bridge_decodeWavAllNative(JNIEnv* env, jobject object, jstring path)
{
    (void)object;
    if (path == NULL) return (*env)->NewStringUTF(env, "wav error: null path");
    const char* cpath = (*env)->GetStringUTFChars(env, path, NULL);
    if (cpath == NULL) return NULL;
    char out[8192];
    qrg_decode_js8_wav_all(cpath, out, sizeof(out));
    (*env)->ReleaseStringUTFChars(env, path, cpath);
    return (*env)->NewStringUTF(env, out);
}

JNIEXPORT jstring JNICALL
Java_com_drummonds_qrg_Js8Bridge_decodeWavNative(JNIEnv* env, jobject object, jstring path, jint speed)
{
    (void)object;
    if (path == NULL) return (*env)->NewStringUTF(env, "wav error: null path");
    const char* cpath = (*env)->GetStringUTFChars(env, path, NULL);
    if (cpath == NULL) return NULL;
    char out[16384];
    qrg_decode_js8_wav_speed(cpath, speed, out, sizeof(out));
    (*env)->ReleaseStringUTFChars(env, path, cpath);
    return (*env)->NewStringUTF(env, out);
}

JNIEXPORT jstring JNICALL
Java_com_drummonds_qrg_Ft8Bridge_decodeWav(JNIEnv* env, jclass clazz, jstring path)
{
    (void)clazz;
    const char* cpath = (*env)->GetStringUTFChars(env, path, NULL);
    char out[512];
    qrg_decode_ft8_wav(cpath, out, sizeof(out));
    (*env)->ReleaseStringUTFChars(env, path, cpath);
    return (*env)->NewStringUTF(env, out);
}
