#include <errno.h>
#include <limits.h>
#include <stdio.h>
#include <stdlib.h>

int qso2go_decode_ft8_wav(const char* path, char* out, int out_len);
double qso2go_ft8_last_median_dt(void);
int qso2go_ft8_last_dt_count(void);

int main(int argc, char** argv)
{
    if (argc < 3) {
        fprintf(stderr, "Usage: %s out_len wav_path...\n", argv[0]);
        return 2;
    }

    char* end;
    errno = 0;
    const long out_len = strtol(argv[1], &end, 10);
    if (errno || end == argv[1] || *end || out_len < 1 || out_len > INT_MAX)
        return 2;

    char* out = malloc(out_len);
    if (out == NULL)
        return 2;

    for (int i = 2; i < argc; ++i) {
        out[0] = '\0';
        const int count = qso2go_decode_ft8_wav(argv[i], out, (int)out_len);
        printf("### %s %d\n%s\n", argv[i], count, out);
        printf("DT %+.6f %d\n", qso2go_ft8_last_median_dt(), qso2go_ft8_last_dt_count());
    }
    free(out);
    return 0;
}
