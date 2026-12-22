// libvoiceengine_cpu.so: the CPU features the kernel reports, so NativeLibrary.kt can load the fastest variant of
// libvoiceengine this CPU runs. Built for plain ARMv8.0, so it loads on every arm64 phone.
#include <jni.h>
#include <sys/auxv.h>

// getauxval(AT_HWCAP) and getauxval(AT_HWCAP2), in that order; null if the array couldn't be made.
JNIEXPORT jlongArray JNICALL Java_dev_opencode_voiceengine_NativeLibrary_hwcaps(JNIEnv * env, jobject self) {
    (void) self;
    const jlong caps[2] = { (jlong) getauxval(AT_HWCAP), (jlong) getauxval(AT_HWCAP2) };
    jlongArray out = (*env)->NewLongArray(env, 2);
    if (out) (*env)->SetLongArrayRegion(env, out, 0, 2, caps);
    return out;
}
