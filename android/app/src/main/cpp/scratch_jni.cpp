#include "scratch_detector.h"
#include "candidate_jni.h"
#include <jni.h>
#include <cstdint>
#include <new>
extern "C" JNIEXPORT jdoubleArray JNICALL
Java_com_prismtest_scope_NativeScratch_analyze(JNIEnv* env, jobject, jobject buffer,
        jint offset, jint row_stride, jint pixel_stride, jint width, jint height) {
    const auto view=prism::candidate_view(env,buffer,offset,row_stride,pixel_stride,width,height);
    if(!view) return nullptr;
    try {
        const auto result = prism::detect_surface_scratch(*view);
        std::vector<jdouble> values{result.score,result.peak_contrast,static_cast<double>(result.supported_pixels),
            result.location_threshold,static_cast<double>(result.lines.size())};
        prism::append_candidates(values,result.lines);
        return prism::candidate_array(env,values);
    } catch (const std::bad_alloc&) {
        env->ThrowNew(env->FindClass("java/lang/OutOfMemoryError"), "Cannot allocate surface scratch buffers");
        return nullptr;
    }
}
