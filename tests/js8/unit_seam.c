// Test-only seam: include the real implementation to exercise CRC/FEC and
// unsupported frame rejection without introducing test exports into the APK.
#include "../../app/src/main/cpp/js8_decode.c"
int qso2go_js8_test_bp(const float *llr, uint8_t *bits) { return js8_bp(llr,bits); }
int qso2go_js8_test_unpack(const uint8_t *bits,char *out,int size) { return unpack_js8(bits,out,size); }
