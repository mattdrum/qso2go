#include "fft.h"

#include <algorithm>
#include <cassert>
#include <cmath>
#include <map>
#include <mutex>

// Decoder workers already divide the slot among themselves.
#define POCKETFFT_NO_MULTITHREADING
#define POCKETFFT_CACHE_SIZE 32
#include "pocketfft_hdronly.h"

namespace {
const pocketfft::stride_t real_stride{sizeof(double)};
const pocketfft::stride_t complex_stride{sizeof(std::complex<double>)};
const pocketfft::shape_t axes{0};
}

// Retain the optional plan argument for callers that reuse a transform shape.
// pocketfft maintains its own synchronized cache of transform plans.
class Plan {
public:
  explicit Plan(size_t block) : shape{block} {}
  const pocketfft::shape_t shape;
};

Plan *
get_plan(int n, const char *)
{
  static std::mutex mutex;
  static std::map<int, Plan> shapes;
  std::lock_guard<std::mutex> lock(mutex);
  return &shapes.try_emplace(n, n).first->second;
}

std::vector<std::complex<double>>
one_fft(const std::vector<double> &samples, int i0, int block,
        const char *why, Plan *p)
{
  assert(i0 >= 0 && block > 1);
  assert(static_cast<int>(samples.size()) - i0 >= block);
  if (!p)
    p = get_plan(block, why);
  assert(p->shape[0] == static_cast<size_t>(block));

  std::vector<std::complex<double>> out(block / 2 + 1);
  pocketfft::r2c(p->shape, real_stride, complex_stride, 0, pocketfft::FORWARD,
                 samples.data() + i0, out.data(), 1.0);
  return out;
}

ffts_t
ffts(const std::vector<double> &samples, int i0, int block, const char *why)
{
  assert(i0 >= 0 && block > 1 && block % 2 == 0);
  const int nblocks = (static_cast<int>(samples.size()) - i0) / block;
  ffts_t bins(nblocks);
  Plan *p = get_plan(block, why);
  for (int si = 0; si < nblocks; ++si)
    bins[si] = one_fft(samples, i0 + si * block, block, why, p);
  return bins;
}

std::vector<std::complex<double>>
one_fft_c(const std::vector<double> &samples, int i0, int block, const char *)
{
  assert(i0 >= 0 && block > 1);
  std::vector<std::complex<double>> out(block);
  const int available = std::clamp(static_cast<int>(samples.size()) - i0, 0, block);
  for (int i = 0; i < available; ++i)
    out[i] = samples[i0 + i];

  // The real-to-full-complex transform and complex inverse each use 1/sqrt(N).
  pocketfft::c2c({out.size()}, complex_stride, complex_stride, axes,
                 pocketfft::FORWARD, out.data(), out.data(), 1.0 / std::sqrt(block));
  return out;
}

std::vector<std::complex<double>>
one_fft_cc(const std::vector<std::complex<double>> &samples, int i0, int block,
           const char *)
{
  assert(i0 >= 0 && block > 1);
  std::vector<std::complex<double>> out(block);
  const int available = std::clamp(static_cast<int>(samples.size()) - i0, 0, block);
  if (available)
    std::copy_n(samples.data() + i0, available, out.data());

  pocketfft::c2c({out.size()}, complex_stride, complex_stride, axes,
                 pocketfft::FORWARD, out.data(), out.data(), 1.0);
  return out;
}

std::vector<std::complex<double>>
one_ifft_cc(const std::vector<std::complex<double>> &bins, const char *)
{
  std::vector<std::complex<double>> out(bins.size());
  if (!bins.empty())
    pocketfft::c2c({out.size()}, complex_stride, complex_stride, axes,
                   pocketfft::BACKWARD, bins.data(), out.data(),
                   1.0 / std::sqrt(bins.size()));
  return out;
}

std::vector<double>
one_ifft(const std::vector<std::complex<double>> &bins, const char *)
{
  assert(!bins.empty());
  std::vector<double> out(2 * (bins.size() - 1));
  pocketfft::c2r({out.size()}, complex_stride, real_stride, 0, pocketfft::BACKWARD,
                 bins.data(), out.data(), 1.0);
  return out;
}

//
// return the analytic signal for signal x,
// just like scipy.signal.hilbert(), from which
// this code is copied.
//
// the return value is x + iy, where y is the hilbert transform of x.
//
std::vector<std::complex<double>>
analytic(const std::vector<double> &x, const char *why)
{
  size_t n = x.size();

  std::vector<std::complex<double>> y = one_fft_c(x, 0, n, why);
  assert(y.size() == n);

  // leave y[0] alone.
  // double the first (positive) half of the spectrum.
  // zero out the second (negative) half of the spectrum.
  // y[n/2] is the nyquist bucket if n is even; leave it alone.
  if((n % 2) == 0){
    for(size_t i = 1; i < n/2; i++)
      y[i] *= 2;
    for(size_t i = n/2+1; i < n; i++)
      y[i] = 0;
  } else {
    for(size_t i = 1; i < (n+1)/2; i++)
      y[i] *= 2;
    for(size_t i = (n+1)/2; i < n; i++)
      y[i] = 0;
  }
      
  std::vector<std::complex<double>> z = one_ifft_cc(y, why);

  return z;
}

//
// general-purpose shift x in frequency by hz.
// uses hilbert transform to avoid sidebands.
// but it does wrap around at 0 hz and the nyquist frequency.
//
// note analytic() does an FFT over the whole signal, which
// is expensive, and often re-used, but it turns out it
// isn't a big factor in overall run-time.
//
// like weakutil.py's freq_shift().
//
std::vector<double>
hilbert_shift(const std::vector<double> &x, double hz0, double hz1, int rate)
{
  // y = scipy.signal.hilbert(x)
  std::vector<std::complex<double>> y = analytic(x, "hilbert_shift");
  assert(y.size() == x.size());

  double dt = 1.0 / rate;
  int n = x.size();

  std::vector<double> ret(n);
  
  for(int i = 0; i < n; i++){
    // complex "local oscillator" at hz.
    double hz = hz0 + (i / (double)n) * (hz1 - hz0);
    std::complex<double> lo = std::exp(std::complex<double>(0.0, 2 * M_PI * hz * dt * i));
    ret[i] = (lo * y[i]).real();
  }

  return ret;
}
