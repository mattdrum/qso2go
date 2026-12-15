// SPDX-License-Identifier: GPL-3.0-or-later
#include "skimmer.h"
#include <jni.h>

// SkimmerBridge must serialize every call on a handle, including snapshot,
// drain and destroy. Clear the caller's handle after destruction.
static q2g_skim* skim(jlong handle)
{
    return reinterpret_cast<q2g_skim*>(handle);
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_drummonds_qso2go_SkimmerBridge_create(JNIEnv*, jobject, jint mode, jint sample_rate,
                                               jint maximum, jdouble seconds)
{
    return reinterpret_cast<jlong>(q2g_skim_create(mode, sample_rate, maximum, seconds));
}

extern "C" JNIEXPORT void JNICALL
Java_com_drummonds_qso2go_SkimmerBridge_destroy(JNIEnv*, jobject, jlong h)
{
    q2g_skim_destroy(skim(h));
}

extern "C" JNIEXPORT void JNICALL
Java_com_drummonds_qso2go_SkimmerBridge_setMaxChannels(JNIEnv*, jobject, jlong h, jint n)
{
    q2g_skim_set_max_channels(skim(h), n);
}

extern "C" JNIEXPORT void JNICALL
Java_com_drummonds_qso2go_SkimmerBridge_setSilenceTimeout(JNIEnv*, jobject, jlong h, jdouble seconds)
{
    q2g_skim_set_silence_timeout(skim(h), seconds);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_drummonds_qso2go_SkimmerBridge_process(JNIEnv* env, jobject, jlong h, jshortArray pcm, jint n)
{
    if (!h || !pcm || n < 0 || n > env->GetArrayLength(pcm)) return 0;
    jshort* samples = env->GetShortArrayElements(pcm, nullptr);
    if (!samples) return 0;
    int count = q2g_skim_process(skim(h), samples, n);
    env->ReleaseShortArrayElements(pcm, samples, JNI_ABORT);
    return count < 0 ? 0 : count;
}

extern "C" JNIEXPORT jdoubleArray JNICALL
Java_com_drummonds_qso2go_SkimmerBridge_snapshot(JNIEnv* env, jobject, jlong h)
{
    const int count = q2g_skim_channel_count(skim(h));
    jdoubleArray result = env->NewDoubleArray(7 * count);
    if (!result) return nullptr;
    for (int i = 0; i < count; ++i) {
        q2g_skim_info a{};
        if (!q2g_skim_channel_info(skim(h), i, &a)) break;
        const jdouble row[] = {double(a.id), a.pitch_hz, a.rate, a.snr_db,
                               double(a.state), a.last_active_s, a.age_s};
        env->SetDoubleArrayRegion(result, i * 7, 7, row);
        if (env->ExceptionCheck()) return nullptr;
    }
    return result;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_drummonds_qso2go_SkimmerBridge_drain(JNIEnv* env, jobject, jlong h, jint id)
{
    // The CW alphabet consists of non-NUL BMP characters, whose UTF-8
    // encodings also work with NewStringUTF.
    try {
        std::string text;
        char buf[512];
        while (int n = q2g_skim_drain_text(skim(h), id, buf, sizeof(buf))) text.append(buf,n);
        return env->NewStringUTF(text.c_str());
    } catch (...) { return nullptr; }
}
