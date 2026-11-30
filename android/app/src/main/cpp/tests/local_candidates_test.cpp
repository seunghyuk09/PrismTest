#include "../local_candidates.h"
#include "../scratch_detector.h"
#include <cassert>
#include <cmath>
#include <iostream>
#include <vector>

int main() {
    constexpr int w=256,h=256;
    std::vector<std::uint8_t> pixels(w*h,18);
    auto regions=[&] { return prism::detect_regions({pixels.data(),w,h,w,1},true,true); };
    auto lines=[&] { return prism::detect_surface_scratch({pixels.data(),w,h,w,1}); };
    assert(regions().haze.empty());assert(regions().dark.empty());assert(lines().lines.empty());
    for(int y=0;y<h;++y)for(int x=0;x<w;++x)pixels[y*w+x]=20+x/2;
    assert(regions().haze.empty()); // linear background illumination
    std::fill(pixels.begin(),pixels.end(),18);pixels[128*w+128]=180;
    std::cout<<"dot haze="<<regions().haze.size()<<'\n';
    assert(regions().haze.empty());assert(lines().lines.empty());
    std::fill(pixels.begin(),pixels.end(),18);
    for(int x=25;x<230;++x)pixels[128*w+x]=80;
    std::cout<<"line haze="<<regions().haze.size()<<" lines="<<lines().lines.size()<<'\n';
    assert(regions().haze.empty());
    const auto line=lines();assert(line.lines.size()==1);
    for(auto p:line.lines[0].points)assert(std::abs(p.y-128.5)<.01);
    for(int y=0;y<h;++y)for(int x=0;x<w;++x)pixels[y*w+x]=y<128?18:100;
    assert(regions().haze.empty());assert(lines().lines.empty()); // sharp one-sided reflection edge
    for(int y=0;y<h;++y)for(int x=0;x<w;++x) {
        const double dx=x-128.,dy=y-128.;
        pixels[y*w+x]=static_cast<std::uint8_t>(18+24*std::exp(-(dx*dx+dy*dy)/(2*14.*14.)));
    }
    const auto cloud=regions();
    std::cout<<"cloud haze="<<cloud.haze.size()<<" score="<<cloud.haze_score<<'\n';
    assert(!cloud.haze.empty() && cloud.haze_score>3);
    assert(lines().lines.empty());
    assert(cloud.haze[0].left<128 && cloud.haze[0].right>128);
    assert(cloud.haze[0].points.size()>=3 && cloud.haze[0].points.size()<=12);
    // A region clipped by the ROI and saturated illumination do not become localized haze.
    for(int y=0;y<h;++y)for(int x=0;x<w;++x) {
        const double dx=x-2.,dy=y-128.;pixels[y*w+x]=static_cast<std::uint8_t>(18+24*std::exp(-(dx*dx+dy*dy)/(2*14.*14.)));
    }
    assert(regions().haze.empty());
    std::fill(pixels.begin(),pixels.end(),255);assert(regions().haze.empty());assert(lines().lines.empty());
    std::fill(pixels.begin(),pixels.end(),50);
    for(int y=125;y<130;++y)for(int x=126;x<131;++x)pixels[y*w+x]=8;
    assert(!regions().dark.empty());
    // Source strides, offsets and coarse-grid coordinates must agree with packed input.
    const auto packed=regions();const int stride=w*2+7;
    std::vector<std::uint8_t> padded(11+stride*h);
    for(int y=0;y<h;++y)for(int x=0;x<w;++x)padded[11+y*stride+x*2]=pixels[y*w+x];
    const auto other=prism::detect_regions({padded.data()+11,w,h,stride,2},true,true);
    assert(other.dark.size()==packed.dark.size() && other.dark[0].left==packed.dark[0].left);
    constexpr int fw=3840,fh=2160;
    std::vector<std::uint8_t> full(fw*fh);
    for(int y=0;y<fh;++y)for(int x=0;x<fw;++x) {
        const double dx=x-1920.,dy=y-1080.;full[y*fw+x]=static_cast<std::uint8_t>(18+30*std::exp(-(dx*dx+dy*dy)/(2*120.*120.)));
    }
    const auto fourk=prism::detect_regions({full.data(),fw,fh,fw,1},true,false);
    assert(!fourk.haze.empty() && fourk.sample_step==15);
    for(const auto& c:fourk.haze)assert(c.left>=0 && c.top>=0 && c.right<=fw && c.bottom<=fh);
    std::cout<<"PASS: uniform, gradient, dot, line location, sharp edge, diffuse cloud, clipped ROI, glare, dark spot, strides, 4K bounds\n";
}
