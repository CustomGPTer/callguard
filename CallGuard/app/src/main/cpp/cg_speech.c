// Bridge between CallGuard and the on-device speech engine (whisper.cpp).
// Everything runs on the phone; no audio or text leaves it.
#include <jni.h>
#include <android/asset_manager.h>
#include <android/asset_manager_jni.h>
#include <stdbool.h>
#include <string.h>
#include "whisper.h"

#define UNUSED(x) (void)(x)

static size_t asset_read(void *ctx, void *output, size_t read_size) { return AAsset_read((AAsset *) ctx, output, read_size); }
static bool asset_is_eof(void *ctx) { return AAsset_getRemainingLength64((AAsset *) ctx) <= 0; }
static void asset_close(void *ctx) { AAsset_close((AAsset *) ctx); }

JNIEXPORT jlong JNICALL
Java_uk_jj_callguard_speech_Speech_open(JNIEnv *env, jclass cls, jobject assetManager, jstring path) {
    UNUSED(cls);
    const char *p = (*env)->GetStringUTFChars(env, path, NULL);
    AAssetManager *am = AAssetManager_fromJava(env, assetManager);
    AAsset *asset = AAssetManager_open(am, p, AASSET_MODE_STREAMING);
    (*env)->ReleaseStringUTFChars(env, path, p);
    if (!asset) return 0;
    whisper_model_loader loader = { .context = asset, .read = &asset_read, .eof = &asset_is_eof, .close = &asset_close };
    struct whisper_context_params cp = whisper_context_default_params();
    cp.use_gpu = false;
    return (jlong) whisper_init_with_params(&loader, cp);
}

JNIEXPORT void JNICALL
Java_uk_jj_callguard_speech_Speech_close(JNIEnv *env, jclass cls, jlong ctx) {
    UNUSED(env); UNUSED(cls);
    if (ctx) whisper_free((struct whisper_context *) ctx);
}

// Writes down one stretch of 16 kHz mono audio. Returns 0 when it worked.
JNIEXPORT jint JNICALL
Java_uk_jj_callguard_speech_Speech_run(JNIEnv *env, jclass cls, jlong ctx, jint threads, jfloatArray audio) {
    UNUSED(cls);
    struct whisper_context *c = (struct whisper_context *) ctx;
    jfloat *data = (*env)->GetFloatArrayElements(env, audio, NULL);
    const jsize n = (*env)->GetArrayLength(env, audio);
    // Beam search: a little slower than greedy, but noticeably fewer wrong words on phone-quality audio.
    struct whisper_full_params p = whisper_full_default_params(WHISPER_SAMPLING_BEAM_SEARCH);
    p.beam_search.beam_size = 5;
    p.greedy.best_of = 5;
    p.print_realtime = false;
    p.print_progress = false;
    p.print_timestamps = false;
    p.print_special = false;
    p.translate = false;
    p.language = "en";
    p.n_threads = threads;
    p.no_context = true;
    p.single_segment = false;
    p.suppress_blank = true;
    p.suppress_nst = true;
    whisper_reset_timings(c);
    int r = whisper_full(c, p, data, n);
    (*env)->ReleaseFloatArrayElements(env, audio, data, JNI_ABORT);
    return r;
}

JNIEXPORT jint JNICALL
Java_uk_jj_callguard_speech_Speech_count(JNIEnv *env, jclass cls, jlong ctx) {
    UNUSED(env); UNUSED(cls);
    return whisper_full_n_segments((struct whisper_context *) ctx);
}

// Raw UTF-8 bytes: a piece of text can end part-way through a character, which NewStringUTF can't take.
JNIEXPORT jbyteArray JNICALL
Java_uk_jj_callguard_speech_Speech_textBytes(JNIEnv *env, jclass cls, jlong ctx, jint i) {
    UNUSED(cls);
    const char *t = whisper_full_get_segment_text((struct whisper_context *) ctx, i);
    jsize n = t ? (jsize) strlen(t) : 0;
    jbyteArray out = (*env)->NewByteArray(env, n);
    if (out && n > 0) (*env)->SetByteArrayRegion(env, out, 0, n, (const jbyte *) t);
    return out;
}

// Segment start and end, in hundredths of a second.
JNIEXPORT jlong JNICALL
Java_uk_jj_callguard_speech_Speech_start(JNIEnv *env, jclass cls, jlong ctx, jint i) {
    UNUSED(env); UNUSED(cls);
    return whisper_full_get_segment_t0((struct whisper_context *) ctx, i);
}

JNIEXPORT jlong JNICALL
Java_uk_jj_callguard_speech_Speech_end(JNIEnv *env, jclass cls, jlong ctx, jint i) {
    UNUSED(env); UNUSED(cls);
    return whisper_full_get_segment_t1((struct whisper_context *) ctx, i);
}
