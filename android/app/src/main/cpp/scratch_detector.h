#pragma once
#include "dig_detector.h"
namespace prism {
struct ScratchResult {
    double score = 0;
    double peak_contrast = 0;
    int supported_pixels = 0;
};
// Local bright OR dark narrow ridges with longitudinal support. Optical line evidence,
// not a material diagnosis, physical width measurement, or validated escape rate.
ScratchResult detect_surface_scratch(GrayView image);
}
