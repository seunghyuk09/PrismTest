#include "local_candidates.h"
#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <limits>

namespace prism {
namespace {
struct Component {
    int left, top, right, bottom;
    std::vector<int> cells;
};
template<class Value, class Accept>
std::vector<Component> components(const std::vector<Value>& image, int w, int h, Accept accept) {
    std::vector<std::uint8_t> seen(image.size(), 0);
    std::vector<Component> out;
    for (int i=0;i<w*h;++i) {
        if (seen[i] || !accept(image[i])) continue;
        Component c{i%w,i/w,i%w,i/w,{i}}; seen[i]=1;
        for (std::size_t at=0;at<c.cells.size();++at) {
            const int p=c.cells[at], x=p%w, y=p/w;
            c.left=std::min(c.left,x); c.right=std::max(c.right,x);
            c.top=std::min(c.top,y); c.bottom=std::max(c.bottom,y);
            for (int dy=-1;dy<=1;++dy) for (int dx=-1;dx<=1;++dx) {
                const int xx=x+dx, yy=y+dy;
                if ((!dx&&!dy) || xx<0 || yy<0 || xx>=w || yy>=h) continue;
                const int q=yy*w+xx;
                if (!seen[q] && accept(image[q])) { seen[q]=1; c.cells.push_back(q); }
            }
        }
        // Discard large areas immediately; do not retain every noisy component in memory.
        if (c.cells.size() <= image.size()/3 && out.size()<4096) out.push_back(std::move(c));
    }
    return out;
}
std::vector<float> blur(const std::vector<float>& input,int w,int h,int radius) {
    std::vector<double> integral(static_cast<std::size_t>(w+1)*(h+1),0);
    for(int y=0;y<h;++y) {
        double row=0;
        for(int x=0;x<w;++x) {
            row+=input[y*w+x];
            integral[(y+1)*(w+1)+x+1]=integral[y*(w+1)+x+1]+row;
        }
    }
    std::vector<float> out(input.size());
    for(int y=0;y<h;++y) for(int x=0;x<w;++x) {
        const int l=std::max(0,x-radius), r=std::min(w,x+radius+1);
        const int t=std::max(0,y-radius), b=std::min(h,y+radius+1);
        out[y*w+x]=static_cast<float>((integral[b*(w+1)+r]-integral[t*(w+1)+r]-
            integral[b*(w+1)+l]+integral[t*(w+1)+l])/((r-l)*(b-t)));
    }
    return out;
}
double cross(LocalPoint a,LocalPoint b,LocalPoint c) {
    return (b.x-a.x)*(c.y-a.y)-(b.y-a.y)*(c.x-a.x);
}
std::vector<LocalPoint> hull(std::vector<LocalPoint> points) {
    std::sort(points.begin(),points.end(),[](auto a,auto b){return a.x==b.x?a.y<b.y:a.x<b.x;});
    if(points.size()<3) return points;
    std::vector<LocalPoint> result;
    for(auto p:points) {
        while(result.size()>1 && cross(result[result.size()-2],result.back(),p)<=0) result.pop_back();
        result.push_back(p);
    }
    const auto lower=result.size();
    for(auto it=points.rbegin()+1;it!=points.rend();++it) {
        while(result.size()>lower && cross(result[result.size()-2],result.back(),*it)<=0) result.pop_back();
        result.push_back(*it);
    }
    result.pop_back();
    if(result.size()>12) {
        std::vector<LocalPoint> sampled;
        for(int i=0;i<12;++i) sampled.push_back(result[i*result.size()/12]);
        return sampled;
    }
    return result;
}
void top(std::vector<LocalCandidate>& candidates) {
    std::stable_sort(candidates.begin(),candidates.end(),[](const auto& a,const auto& b){
        return a.contrast*std::sqrt(a.pixels)>b.contrast*std::sqrt(b.pixels);
    });
    if(candidates.size()>32) candidates.resize(32);
}
}

std::vector<LocalCandidate> localize_lines(const std::vector<std::uint8_t>& response,
        int w,int h,int margin,double threshold) {
    std::vector<LocalCandidate> out;
    for(const auto& c:components(response,w,h,[&](int v){return v>=threshold;})) {
        const auto n=c.cells.size();
        if(n<6 || (c.right-c.left<4 && c.bottom-c.top<4) ||
           c.left<margin || c.top<margin || c.right>=w-margin || c.bottom>=h-margin) continue;
        double sx=0,sy=0,sxx=0,syy=0,sxy=0,sum=0;
        for(int p:c.cells) { const double x=p%w+.5,y=p/w+.5;
            sx+=x;sy+=y;sxx+=x*x;syy+=y*y;sxy+=x*y;sum+=response[p]; }
        const double mx=sx/n,my=sy/n,xx=sxx/n-mx*mx,yy=syy/n-my*my,xy=sxy/n-mx*my;
        const double delta=std::sqrt(std::max(0.0,(xx-yy)*(xx-yy)+4*xy*xy));
        const double major=(xx+yy+delta)/2,minor=(xx+yy-delta)/2;
        if(major/std::max(.25,minor)<9) continue;
        const double theta=.5*std::atan2(2*xy,xx-yy),ax=std::cos(theta),ay=std::sin(theta);
        double low=std::numeric_limits<double>::max(),high=-low;
        for(int p:c.cells) { const double u=(p%w+.5-mx)*ax+(p/w+.5-my)*ay;low=std::min(low,u);high=std::max(high,u); }
        if(high-low<5) continue;
        constexpr int bins=8;
        std::array<double,bins> bx{},by{},weight{};
        for(int p:c.cells) {
            const double x=p%w+.5,y=p/w+.5,u=(x-mx)*ax+(y-my)*ay;
            const int bin=std::min(bins-1,static_cast<int>((u-low)/(high-low)*bins));
            bx[bin]+=x*response[p];by[bin]+=y*response[p];weight[bin]+=response[p];
        }
        LocalCandidate line{static_cast<double>(c.left),static_cast<double>(c.top),
            c.right+1.0,c.bottom+1.0,sum/n,static_cast<int>(n),{}};
        for(int i=0;i<bins;++i) if(weight[i]>0) line.points.push_back({bx[i]/weight[i],by[i]/weight[i]});
        if(line.points.size()>1) out.push_back(std::move(line));
    }
    top(out);return out;
}

RegionResult detect_regions(GrayView image,bool diffuse,bool dark) {
    RegionResult result;
    const int w=image.width,h=image.height;
    if(!image.data || w<24 || h<24 || image.pixel_stride<1 || image.row_stride<1 ||
       static_cast<std::int64_t>(w)*h>8294400) return result;
    // Regional evidence is deliberately bounded to a coarse grid. Thin lines stay in
    // the full-resolution scratch core; these approximate regions are not defect sizes.
    const int step=std::max(1,(std::max(w,h)+255)/256);
    const int gw=(w+step-1)/step,gh=(h+step-1)/step;
    result.sample_step=step;
    std::vector<float> grid(gw*gh,0),clipped(gw*gh,0);
    for(int gy=0;gy<gh;++gy) for(int gx=0;gx<gw;++gx) {
        int count=0,sum=0,clip=0;
        for(int y=gy*step;y<std::min(h,(gy+1)*step);++y)
            for(int x=gx*step;x<std::min(w,(gx+1)*step);++x) {
                const int v=image.data[y*image.row_stride+x*image.pixel_stride];
                sum+=v;clip+=v>=250;++count;
            }
        grid[gy*gw+gx]=static_cast<float>(sum)/count;
        clipped[gy*gw+gx]=static_cast<float>(clip)/count;
    }
    if(diffuse) {
        const int radius=std::clamp(std::min(gw,gh)/64,2,4),offset=radius*3,margin=offset+radius;
        const auto small=blur(grid,gw,gh,1),broad=blur(grid,gw,gh,radius);
        const auto glare=blur(clipped,gw,gh,margin);
        std::vector<float> response(grid.size(),0);
        constexpr std::array<std::array<int,2>,4> directions{{{{1,0}},{{0,1}},{{1,1}},{{1,-1}}}};
        for(int y=margin;y<gh-margin;++y) for(int x=margin;x<gw-margin;++x) {
            const int at=y*gw+x;
            if(glare[at]>1e-7f) continue;
            float best=0;
            for(auto d:directions) {
                const int shift=(d[0]+d[1]*gw)*offset;
                const float value=std::max(0.f,std::min(broad[at]-broad[at-shift],broad[at]-broad[at+shift]));
                const float fine=std::max(0.f,std::min(small[at]-small[at-shift],small[at]-small[at+shift]));
                if(value>=.70f*fine) best=std::max(best,value);
            }
            response[at]=best;
        }
        for(const auto& c:components(response,gw,gh,[](float v){return v>=3.f;})) {
            if(c.cells.size()<12 || std::min(c.right-c.left+1,c.bottom-c.top+1)<radius*2 ||
               c.left<=margin || c.top<=margin || c.right>=gw-margin-1 || c.bottom>=gh-margin-1) continue;
            double contrast=0;std::vector<LocalPoint> boundary;
            for(int p:c.cells) {
                contrast+=response[p];
                const int x=p%gw,y=p/gw;
                if(response[p-1]<3 || response[p+1]<3 || response[p-gw]<3 || response[p+gw]<3) {
                    boundary.push_back({static_cast<double>(x*step),static_cast<double>(y*step)});
                    boundary.push_back({static_cast<double>(std::min(w,(x+1)*step)),static_cast<double>(std::min(h,(y+1)*step))});
                }
            }
            contrast/=c.cells.size();
            result.haze.push_back({static_cast<double>(c.left*step),static_cast<double>(c.top*step),
                static_cast<double>(std::min(w,(c.right+1)*step)),static_cast<double>(std::min(h,(c.bottom+1)*step)),
                contrast,static_cast<int>(c.cells.size())*step*step,hull(std::move(boundary))});
            result.haze_score=std::max(result.haze_score,contrast);
        }
        top(result.haze);
    }
    if(dark) {
        const auto background=blur(grid,gw,gh,4),glare=blur(clipped,gw,gh,4);
        std::vector<float> response(grid.size(),0);
        for(int y=5;y<gh-5;++y) for(int x=5;x<gw-5;++x) {
            const int at=y*gw+x;
            if(glare[at]<=1e-7f) {
                const float surround=std::min({background[at-5],background[at+5],
                    background[at-5*gw],background[at+5*gw]});
                response[at]=std::max(0.f,std::min(background[at],surround)-grid[at]);
            }
        }
        for(const auto& c:components(response,gw,gh,[](float v){return v>=6.f;})) {
            const int cw=c.right-c.left+1,ch=c.bottom-c.top+1;
            if(c.cells.size()>static_cast<std::size_t>(std::max(9,gw*gh/200)) || std::max(cw,ch)>3*std::min(cw,ch)) continue;
            double contrast=0;for(int p:c.cells) contrast+=response[p];contrast/=c.cells.size();
            result.dark.push_back({static_cast<double>(c.left*step),static_cast<double>(c.top*step),
                static_cast<double>(std::min(w,(c.right+1)*step)),static_cast<double>(std::min(h,(c.bottom+1)*step)),
                contrast,static_cast<int>(c.cells.size())*step*step,{}});
        }
        top(result.dark);
    }
    return result;
}
}
