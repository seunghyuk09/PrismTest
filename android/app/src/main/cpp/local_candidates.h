#pragma once
#include "dig_detector.h"
#include <vector>

namespace prism {
struct LocalPoint { double x, y; };
// Buffer-pixel coordinates; right/bottom exclusive. Points are a centre line or
// a coarse region hull, never a physical width/depth or a confirmed material label.
struct LocalCandidate {
    double left, top, right, bottom, contrast;
    int pixels;
    std::vector<LocalPoint> points;
};
std::vector<LocalCandidate> localize_lines(const std::vector<std::uint8_t>& response,
    int width, int height, int margin, double threshold);
struct RegionResult {
    double haze_score = 0;
    int sample_step = 1;
    std::vector<LocalCandidate> haze, dark;
};
RegionResult detect_regions(GrayView image, bool diffuse, bool dark);
}
