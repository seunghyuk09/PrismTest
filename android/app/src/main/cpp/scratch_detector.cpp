#include "scratch_detector.h"
#include <algorithm>
#include <array>
#include <cstdint>
#include <cstdlib>
#include <vector>

namespace prism {
ScratchResult detect_surface_scratch(GrayView image) {
    ScratchResult result;
    const int w = image.width, h = image.height;
    if (!image.data || w < 15 || h < 15 || image.pixel_stride < 1 || image.row_stride < 1 ||
        static_cast<std::int64_t>(w) * h > 8294400) return result;
    const auto size = static_cast<std::size_t>(w) * h;
    std::vector<std::uint8_t> gray(size), ridge(size), supported(size, 0);
    for (int y = 0; y < h; ++y) for (int x = 0; x < w; ++x)
        gray[static_cast<std::size_t>(y) * w + x] = image.data[y * image.row_stride + x * image.pixel_stride];
    // t follows the line, n crosses it. Width tests stay within 1–3 source pixels;
    // intermediate angles use longer tangent support, not a resized/blurred bitmap.
    constexpr std::array<std::array<int, 2>, 8> directions{{
        {{1,0}}, {{0,1}}, {{1,1}}, {{1,-1}}, {{2,1}}, {{1,2}}, {{2,-1}}, {{1,-2}}
    }};
    constexpr int margin = 7;
    for (const auto& direction : directions) {
        const int tx = direction[0], ty = direction[1];
        const int nx = -ty, ny = tx;
        const int scales = std::max(std::abs(tx), std::abs(ty)) == 1 ? 2 : 1;
        for (int scale = 1; scale <= scales; ++scale) {
            std::fill(ridge.begin(), ridge.end(), 0);
            const int across = (ny * w + nx) * scale;
            for (int y = 3; y < h - 3; ++y) for (int x = 3; x < w - 3; ++x) {
                const int at = y * w + x;
                const int c = gray[at], a = gray[at - across], b = gray[at + across];
                if (c >= 250 || a >= 250 || b >= 250) continue;
                ridge[at] = static_cast<std::uint8_t>(std::max(0,
                    std::max(std::min(c-a,c-b), std::min(a-c,b-c))));
            }
            const int along = ty * w + tx;
            for (int y = margin; y < h - margin; ++y) for (int x = margin; x < w - margin; ++x) {
                const int at = y * w + x;
                int value = ridge[at];
                for (int k = 1; k <= 2 && value; ++k)
                    value = std::min(value, std::min(static_cast<int>(ridge[at-k*along]), static_cast<int>(ridge[at+k*along])));
                supported[at] = std::max(supported[at], static_cast<std::uint8_t>(value));
            }
        }
    }
    std::array<int, 256> histogram{};
    int pixels = 0;
    for (int y = margin; y < h - margin; ++y) for (int x = margin; x < w - margin; ++x) {
        const int value = supported[y*w+x];
        ++histogram[value]; ++pixels;
        if (value) ++result.supported_pixels;
        result.peak_contrast = std::max(result.peak_contrast, static_cast<double>(value));
    }
    // Mean of a small top tail reduces a single-pixel maximum's instability. Include zeros
    // when evidence is sparse. This is a feature, never an invented pass/fail threshold.
    int remaining = std::max(3, pixels / 50000);
    const int count = remaining;
    double sum = 0;
    for (int value = 255; value >= 0 && remaining; --value) {
        const int used = std::min(remaining, histogram[value]);
        sum += value * used; remaining -= used;
    }
    result.score = sum / count;
    // Locations are a separate conservative candidate gate. The v27 calibrated
    // feature above remains byte-for-byte the same computation.
    result.lines = localize_lines(supported,w,h,margin,result.location_threshold);
    return result;
}
}
