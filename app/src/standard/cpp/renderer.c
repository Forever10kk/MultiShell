#include <android/dlext.h>
#include <android/log.h>
#include <dlfcn.h>
#include <fcntl.h>
#include <jni.h>

// The isolated service receives a sealed, read-only engine image from its
// parent. No filesystem access to profiles or other modules is required.
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    JNIEnv *env = NULL;
    if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    jclass cls = (*env)->FindClass(env, "app/multishell/host/RendererDescriptor");
    if (!cls) return JNI_ERR;
    jmethodID method = (*env)->GetStaticMethodID(env, cls, "get", "()I");
    if (!method) return JNI_ERR;
    int fd = (*env)->CallStaticIntMethod(env, cls, method);
    if ((*env)->ExceptionCheck(env) || fd < 0) return JNI_ERR;
    const int required = F_SEAL_WRITE | F_SEAL_GROW | F_SEAL_SHRINK | F_SEAL_SEAL;
    int seals = fcntl(fd, F_GET_SEALS);
    if (seals < 0 || (seals & required) != required) return JNI_ERR;
    android_dlextinfo info = {
        .flags = ANDROID_DLEXT_USE_LIBRARY_FD,
        .library_fd = fd,
    };
    if (!android_dlopen_ext("libcef.so", RTLD_NOW, &info)) {
        __android_log_print(ANDROID_LOG_ERROR, "ShellRuntime", "Renderer library: %s", dlerror());
        return JNI_ERR;
    }
    return JNI_VERSION_1_6;
}
