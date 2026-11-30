#include "candidate_jni.h"
#include <new>
extern "C" JNIEXPORT jdoubleArray JNICALL
Java_com_prismtest_scope_NativeRegions_analyze(JNIEnv* env,jobject,jobject buffer,
        jint offset,jint row,jint pixel,jint w,jint h,jboolean diffuse,jboolean dark) {
    const auto view=prism::candidate_view(env,buffer,offset,row,pixel,w,h);
    if(!view)return nullptr;
    try {
        const auto result=prism::detect_regions(*view,diffuse,dark);
        std::vector<jdouble> values{result.haze_score,static_cast<double>(result.sample_step),
            static_cast<double>(result.haze.size()),static_cast<double>(result.dark.size())};
        prism::append_candidates(values,result.haze);prism::append_candidates(values,result.dark);
        return prism::candidate_array(env,values);
    } catch(const std::bad_alloc&) {
        env->ThrowNew(env->FindClass("java/lang/OutOfMemoryError"),"Cannot allocate regional candidate buffers");
        return nullptr;
    }
}
