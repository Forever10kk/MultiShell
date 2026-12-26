LOCAL_PATH := $(call my-dir)

# Link-time SONAME only. The application explicitly excludes this target.
include $(CLEAR_VARS)
LOCAL_MODULE := cef
LOCAL_SRC_FILES := soname.c
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := msrenderer
LOCAL_SRC_FILES := renderer.c
LOCAL_LDLIBS := -ldl -llog
include $(BUILD_SHARED_LIBRARY)

# Linking to the SONAME puts the verified library in this JNI lookup scope.
include $(CLEAR_VARS)
LOCAL_MODULE := msbindings
LOCAL_SRC_FILES := bindings.c
LOCAL_SHARED_LIBRARIES := cef
LOCAL_LDFLAGS := -Wl,--no-as-needed
include $(BUILD_SHARED_LIBRARY)
