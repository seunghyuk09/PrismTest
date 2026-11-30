#pragma once
#include "dig_detector.h"
#include "local_candidates.h"
namespace prism {
struct ScratchResult {
    double score = 0;
    double peak_contrast = 0;
    int supported_pixels = 0;
    double location_threshold = 4;
    std::vector<LocalCandidate> lines;
};
// Local bright OR dark narrow ridges with longitudinal support. Optical line evidence,
// not a material diagnosis, physical width measurement, or validated escape rate.
ScratchResult detect_surface_scratch(GrayView image);
}
