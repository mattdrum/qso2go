#include <stdio.h>
#include <string.h>
#ifdef QSO2GO_JS8_IMPLEMENTED
int qso2go_decode_js8_wav(const char *, char *, int);
#define decode qso2go_decode_js8_wav
#else
int qso2go_decode_ft8_wav(const char *, char *, int);
#define decode qso2go_decode_ft8_wav
#endif
int main(int argc, char **argv) {
    if (argc != 3) return 2;
    char out[2048];
    int n = decode(argv[1], out, sizeof out);
    printf("count=%d text=%s\n", n, out);
    if (!strcmp(argv[2], "no decode")) return n == 0 && !strcmp(out, argv[2]) ? 0 : 1;
    return n > 0 && !strcmp(out, argv[2]) ? 0 : 1;
}
