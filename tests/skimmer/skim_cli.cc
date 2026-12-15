// SPDX-License-Identifier: GPL-3.0-or-later
#include "skimmer.h"
#include <algorithm>
#include <cstdlib>
#include <fstream>
#include <iomanip>
#include <iostream>
#include <map>
#include <string>
#include <vector>

struct Record {
    q2g_skim_info info{};
    std::string text;
    double spawn = 0, idle = -1, freed = -1;
};

static unsigned read_le(std::istream& in, int bytes)
{
    unsigned value = 0;
    for (int i = 0; i < bytes; ++i) value |= unsigned(in.get()) << (8*i);
    return value;
}

int main(int argc, char** argv)
{
    if (argc < 2 || argc > 5) {
        std::cerr << "usage: skim_cli input.wav [max_channels [timeout_s [mode]]]\n";
        return 2;
    }
    std::ifstream in(argv[1], std::ios::binary);
    if (read_le(in,4) != 0x46464952) return 1;
    in.ignore(4);
    if (read_le(in,4) != 0x45564157) return 1;
    int sr = 0;
    unsigned remaining = 0;
    while (in) {
        unsigned tag = read_le(in,4), size = read_le(in,4);
        if (!in) return 1;
        if (tag == 0x61746164) {
            remaining = size;
            break;
        }
        if (tag == 0x20746d66) {
            if (size < 16 || read_le(in,2) != 1 || read_le(in,2) != 1) return 1;
            sr = read_le(in,4);
            in.ignore(6);
            if (read_le(in,2) != 16) return 1;
            size -= 16;
        }
        in.ignore(size + (size & 1));
    }
    if (!remaining || remaining % 2) return 1;
    std::unique_ptr<q2g_skim, decltype(&q2g_skim_destroy)> handle(
        q2g_skim_create(argc > 4 ? std::atoi(argv[4]) : Q2G_SKIM_CW, sr,
                        argc > 2 ? std::atoi(argv[2]) : 8,
                        argc > 3 ? std::atof(argv[3]) : 30), q2g_skim_destroy);
    auto s = handle.get();
    if (!s) return 1;
    std::vector<int16_t> pcm(sr/20);
    std::map<int,Record> records;
    int64_t total = 0;
    std::cout << std::setprecision(9) << "{\"counts\":[";
    while (remaining) {
        int n = std::min<unsigned>(pcm.size(), remaining/2);
        if (!in.read(reinterpret_cast<char*>(pcm.data()), 2*n)) return 1;
        remaining -= 2*n;
        int count = q2g_skim_process(s,pcm.data(),n);
        if (count < 0) return 1;
        if (total) std::cout << ',';
        total += n;
        double now = double(total)/sr;
        std::cout << '[' << now << ',' << count << ']';
        for (auto& entry : records)
            if (entry.second.freed < 0) entry.second.freed = now;
        for (int i = 0; i < count; ++i) {
            q2g_skim_info a{};
            if (!q2g_skim_channel_info(s,i,&a)) return 1;
            auto& r = records[a.id];
            r.info = a;
            r.freed = -1;
            r.spawn = now-a.age_s;
            if (a.state && r.idle < 0) r.idle = now;
        }
        for (auto& [id,r] : records) {
            if (r.freed >= 0 && r.freed < now) continue;
            char buf[512];
            while (q2g_skim_drain_text(s,id,buf,sizeof(buf))) r.text += buf;
        }
    }
    std::cout << "],\"channels\":[";
    bool first = true;
    for (const auto& [id,r] : records) {
        if (!first) std::cout << ',';
        first = false;
        auto& a = r.info;
        std::cout << "{\"id\":" << id << ",\"pitch\":" << a.pitch_hz
                  << ",\"wpm\":" << a.rate << ",\"snr\":" << a.snr_db
                  << ",\"state\":" << a.state << ",\"spawn\":" << r.spawn
                  << ",\"idle\":" << r.idle << ",\"freed\":" << r.freed
                  << ",\"text\":" << std::quoted(r.text) << '}';
    }
    std::cout << "]}\n";
}
