#include "../scratch_detector.h"
#include <cassert>
#include <chrono>
#include <cmath>
#include <iostream>
#include <vector>

int main() {
    constexpr int w = 128, h = 128;
    std::vector<std::uint8_t> pixels(w*h, 90);
    auto detect = [&] { return prism::detect_surface_scratch({pixels.data(),w,h,w,1}); };
    assert(detect().score == 0);
    for (int y=0;y<h;++y) for (int x=0;x<w;++x) pixels[y*w+x]=20+x;
    assert(detect().score == 0); // smooth illumination gradient
    for (const auto value : {99,81}) {
        std::fill(pixels.begin(),pixels.end(),90);
        for (int x=10;x<w-10;++x) pixels[64*w+x]=value;
        const auto line=detect();
        assert(line.score == 9 && line.supported_pixels > 70);
        const int stride=w*2+13, offset=17;
        std::vector<std::uint8_t> padded(stride*h+offset);
        for (int y=0;y<h;++y) for (int x=0;x<w;++x) padded[offset+y*stride+x*2]=pixels[y*w+x];
        const auto other=prism::detect_surface_scratch({padded.data()+offset,w,h,stride,2});
        assert(other.score==line.score && other.supported_pixels==line.supported_pixels);
    }
    for (const auto value : {99,81}) {
        std::fill(pixels.begin(),pixels.end(),90);
        for (int k=10;k<110;++k) pixels[k*w+k]=value;
        assert(detect().score==9); // diagonal as well as horizontal
    }
    std::fill(pixels.begin(),pixels.end(),90);
    pixels[64*w+64]=150;
    assert(detect().score==0); // isolated point
    for (int y=0;y<h;++y) for (int x=0;x<w;++x) pixels[y*w+x]=y<64?90:130;
    assert(detect().score==0); // wide bright edge
    std::fill(pixels.begin(),pixels.end(),90);
    for(int x=0;x<w;++x) pixels[64*w+x]=255;
    assert(detect().score==0); // clipped line
    assert(prism::detect_surface_scratch({pixels.data(),14,14,w,1}).score==0);
    // Full allowed source size: memory/loop bound and full-resolution faint line retained.
    constexpr int fullw=3840, fullh=2160;
    std::vector<std::uint8_t> full(fullw*fullh,90);
    for(int x=20;x<fullw-20;++x) full[1080*fullw+x]=99;
    const auto start=std::chrono::steady_clock::now();
    const auto result=prism::detect_surface_scratch({full.data(),fullw,fullh,fullw,1});
    assert(result.score==9);
    const auto ms=std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now()-start).count();
    std::cout << "PASS: gradient, bright/dark lines, diagonal, strides, dot, edge, clipping, bounds, full 4K; 4K host time " << ms << " ms\n";
}
