#include <errno.h>
#include <limits.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

int qso2go_decode_ft8_wav(const char* path, char* out, int out_len);
int qso2go_decode_ft4_wav(const char* path, char* out, int out_len);
const char* qso2go_ft4_last_details(void);
double qso2go_ft8_last_median_dt(void);
int qso2go_ft8_last_dt_count(void);

int main(int argc, char** argv)
{
    const int ft4 = argc > 1 && strcmp(argv[1], "--ft4") == 0;
    const int size_arg = ft4 ? 2 : 1;
    if (argc <= size_arg + 1) {
        fprintf(stderr, "Usage: %s [--ft4] out_len wav_path...\n", argv[0]);
        return 2;
    }

    char* end;
    errno = 0;
    const long out_len = strtol(argv[size_arg], &end, 10);
    if (errno || end == argv[size_arg] || *end || out_len < 1 || out_len > INT_MAX)
        return 2;

    char* out = malloc(out_len);
    if (out == NULL)
        return 2;

    for (int i = size_arg + 1; i < argc; ++i) {
        out[0] = '\0';
        const int count = ft4 ? qso2go_decode_ft4_wav(argv[i], out, (int)out_len)
                              : qso2go_decode_ft8_wav(argv[i], out, (int)out_len);
        printf("### %s %d\n%s\n", argv[i], count, out);
        if (ft4) {
            if (count > 0) printf("%s\n", qso2go_ft4_last_details());
        } else {
            printf("DT %+.6f %d\n", qso2go_ft8_last_median_dt(), qso2go_ft8_last_dt_count());
        }
    }
    free(out);
    return 0;
}
