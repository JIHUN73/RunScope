LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE := runscope_yuv
LOCAL_SRC_FILES := frame.cpp
LOCAL_CPPFLAGS := -O3 -std=c++17
LOCAL_LDLIBS := -ljnigraphics
include $(BUILD_SHARED_LIBRARY)
