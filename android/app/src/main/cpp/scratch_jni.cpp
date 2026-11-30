#include "scratch_detector.h"
#include <jni.h>
#include <cstdint>
#include <new>
extern "C" JNIEXPORT jdoubleArray JNICALL
Java_com_prismtest_scope_NativeScratch_analyze(JNIEnv* env, jobject, jobject buffer,
        jint offset, jint row_stride, jint pixel_stride, jint width, jint height) {
    auto* data = static_cast<std::uint8_t*>(env->GetDirectBufferAddress(buffer));
    const auto capacity = env->GetDirectBufferCapacity(buffer);
    const auto end = static_cast<std::int64_t>(offset) + (static_cast<std::int64_t>(height)-1)*row_stride +
        (static_cast<std::int64_t>(width)-1)*pixel_stride;
    if (!data || offset < 0 || width < 1 || height < 1 || row_stride < 1 || pixel_stride < 1 ||
        static_cast<std::int64_t>(width)*height > 8294400 || end < 0 || end >= capacity ||
        (static_cast<std::int64_t>(width)-1)*pixel_stride+1 > row_stride) {
        env->ThrowNew(env->FindClass("java/lang/IllegalArgumentException"), "Invalid scratch luminance bounds");
        return nullptr;
    }
    try {
        const auto result = prism::detect_surface_scratch({data+offset,width,height,row_stride,pixel_stride});
        const jdouble values[]{result.score,result.peak_contrast,static_cast<double>(result.supported_pixels)};
        auto output = env->NewDoubleArray(3);
        if (output) env->SetDoubleArrayRegion(output,0,3,values);
        return output;
    } catch (const std::bad_alloc&) {
        env->ThrowNew(env->FindClass("java/lang/OutOfMemoryError"), "Cannot allocate surface scratch buffers");
        return nullptr;
    }
}
