#pragma once
#include "local_candidates.h"
#include <jni.h>
#include <optional>
#include <algorithm>

namespace prism {
inline std::optional<GrayView> candidate_view(JNIEnv* env,jobject buffer,int offset,int row,int pixel,int w,int h) {
    auto* data=static_cast<std::uint8_t*>(env->GetDirectBufferAddress(buffer));
    const auto capacity=env->GetDirectBufferCapacity(buffer);
    const auto invalid=[&]() -> std::optional<GrayView> {
        env->ThrowNew(env->FindClass("java/lang/IllegalArgumentException"),"Invalid localized candidate luminance bounds");
        return std::nullopt;
    };
    if(!data || offset<0 || w<1 || h<1 || row<1 || pixel<1 ||
       static_cast<std::int64_t>(w)*h>8294400 || (static_cast<std::int64_t>(w)-1)*pixel+1>row) return invalid();
    const auto end=static_cast<std::int64_t>(offset)+(static_cast<std::int64_t>(h)-1)*row+(static_cast<std::int64_t>(w)-1)*pixel;
    if(end>=capacity)return invalid();
    return GrayView{data+offset,w,h,row,pixel};
}
constexpr int candidate_stride=31;
inline void append_candidates(std::vector<jdouble>& out,const std::vector<LocalCandidate>& candidates) {
    for(const auto& c:candidates) {
        const auto start=out.size();out.resize(start+candidate_stride,0);
        out[start]=c.left;out[start+1]=c.top;out[start+2]=c.right;out[start+3]=c.bottom;
        out[start+4]=c.contrast;out[start+5]=c.pixels;
        const auto count=std::min<std::size_t>(12,c.points.size());out[start+6]=count;
        for(std::size_t i=0;i<count;++i){out[start+7+i*2]=c.points[i].x;out[start+8+i*2]=c.points[i].y;}
    }
}
inline jdoubleArray candidate_array(JNIEnv* env,const std::vector<jdouble>& values) {
    auto output=env->NewDoubleArray(static_cast<jsize>(values.size()));
    if(output) env->SetDoubleArrayRegion(output,0,static_cast<jsize>(values.size()),values.data());
    return output;
}
}
