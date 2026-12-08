// Standalone bridge for the pinned exteraHook static library.
// exteraHook copyright exteraHook, 2026; see third_party/exteragram.
#include <jni.h>
extern "C" jint ExteraHookJniOnLoad(JavaVM *vm);
extern "C" void ExteraHookJniOnUnload(JavaVM *vm);
extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *) {
    return ExteraHookJniOnLoad(vm);
}
extern "C" JNIEXPORT void JNICALL JNI_OnUnload(JavaVM *vm, void *) {
    ExteraHookJniOnUnload(vm);
}
