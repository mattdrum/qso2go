#include <jni.h>
#include <stdlib.h>

int qrg_decode_ft8_wav(const char* path, char* out, int out_len);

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
