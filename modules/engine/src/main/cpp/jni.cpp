// Joins Thinker.kt to thinker.cpp. Text crosses as UTF-8 bytes, because JNI's own strings can't hold every letter.
#include <jni.h>
#include <unistd.h>

#include "thinker.h"

namespace {
Thinker * thinker(jlong at) { return reinterpret_cast<Thinker *>(at); }

std::string text(JNIEnv * env, jbyteArray bytes) {
    std::string text(env->GetArrayLength(bytes), '\0');
    env->GetByteArrayRegion(bytes, 0, text.size(), reinterpret_cast<jbyte *>(text.data()));
    return text;
}

jbyteArray bytes(JNIEnv * env, const std::string & text) {
    jbyteArray bytes = env->NewByteArray(text.size());
    env->SetByteArrayRegion(bytes, 0, text.size(), reinterpret_cast<const jbyte *>(text.data()));
    return bytes;
}

// Does the work, and turns a C++ exception into a Java one.
template <typename Work>
auto guarded(JNIEnv * env, Work work) -> decltype(work()) {
    try {
        return work();
    } catch (const std::exception & wrong) {
        env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), wrong.what());
        return {};
    }
}
}

extern "C" JNIEXPORT jlong JNICALL Java_launcher_engine_Thinker_load(JNIEnv * env, jobject, jint file, jint request) {
    return guarded(env, [&]() -> jlong {
        std::unique_ptr<FILE, int (*)(FILE *)> open(fdopen(dup(file), "rb"), fclose);
        if (!open) throw std::runtime_error("The AI model's file can't be opened.");
        return reinterpret_cast<jlong>(new Thinker(open.get(), request));
    });
}

extern "C" JNIEXPORT jbyteArray JNICALL Java_launcher_engine_Thinker_answer(JNIEnv * env, jobject, jlong at, jint request, jbyteArray messages, jbyteArray tools, jobject listener) {
    return guarded(env, [&]() -> jbyteArray {
        jmethodID words = env->GetMethodID(env->GetObjectClass(listener), "words", "([B)V");
        return bytes(env, thinker(at)->answer(request, text(env, messages), text(env, tools), [&](const std::string & so_far) {
            jbyteArray piece = bytes(env, so_far);
            env->CallVoidMethod(listener, words, piece);
            env->DeleteLocalRef(piece);
            if (env->ExceptionCheck()) Thinker::stop(request);
        }));
    });
}

extern "C" JNIEXPORT void JNICALL Java_launcher_engine_Thinker_00024Companion_stop(JNIEnv *, jobject, jint request) { Thinker::stop(request); }

extern "C" JNIEXPORT void JNICALL Java_launcher_engine_Thinker_free(JNIEnv *, jobject, jlong at) { delete thinker(at); }
