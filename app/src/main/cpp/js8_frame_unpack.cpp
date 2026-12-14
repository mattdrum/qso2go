// JS8Call-improved Varicode.cpp / DecodedText.cpp receive-side port.
// (C) 2018 Jordan Sherer <kn4crd@gmail.com> - All Rights Reserved
// SPDX-License-Identifier: GPL-3.0-or-later
// This program is free software under GPL v3 or later; WITHOUT ANY WARRANTY.
// See <https://www.gnu.org/licenses/>. Wire layouts, alphabets, commands and
// JSC codeword decoding are retained from the upstream files cited above.
#include "JS8_JSC/JSC.h"
#include <algorithm>
#include <cstdint>
#include <cstdio>
#include <string>
#include <vector>
#include <unordered_map>

namespace {
constexpr char alphabet[] = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz-+/? .";
constexpr char alnum[] = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ /@";
constexpr uint64_t nbasecall = 37ULL*36*10*27*27*27;
constexpr int nbasegrid = 180*180;
constexpr int nusergrid = nbasegrid+10;
const char *commands[32] = {" SNR?", " DIT DIT", " NACK", " HEARING?", " GRID?", ">", " STATUS?", " STATUS", " HEARING", " MSG", " MSG TO:", " QUERY", " QUERY MSGS", " QUERY CALL", " ACK", " GRID", " INFO?", " INFO", " FB", " HW CPY?", " SK", " RR", " QSL?", " QSL", " CMD", " SNR", " NO", " YES", " 73", " HEARTBEAT SNR", " AGN?", " "};
const char *groups[] = {"<....>", "@ALLCALL", "@JS8NET", "@DX/NA", "@DX/SA", "@DX/EU", "@DX/AS", "@DX/AF", "@DX/OC", "@DX/AN", "@REGION/1", "@REGION/2", "@REGION/3", "@GROUP/0", "@GROUP/1", "@GROUP/2", "@GROUP/3", "@GROUP/4", "@GROUP/5", "@GROUP/6", "@GROUP/7", "@GROUP/8", "@GROUP/9", "@COMMAND", "@CONTROL", "@NET", "@NTS", "@RESERVE/0", "@RESERVE/1", "@RESERVE/2", "@RESERVE/3", "@RESERVE/4", "@APRSIS", "@RAGCHEW", "@JS8", "@EMCOMM", "@ARES", "@MARS", "@AMRRON", "@RACES", "@RAYNET", "@RADAR", "@SKYWARN", "@CQ", "@HB", "@QSO", "@QSOPARTY", "@CONTEST", "@FIELDDAY", "@SOTA", "@IOTA", "@POTA", "@QRP", "@QRO"};
std::string trim(std::string s) { auto a=s.find_first_not_of(' '); if(a==s.npos) return {}; auto b=s.find_last_not_of(' '); return s.substr(a,b-a+1); }
bool validcall(const std::string &s) {
    if (s.empty() || s=="<....>") return false;
    if (s[0]=='@') return true;
    if (s.size()<3 || s.size()>11) return false;
    bool digit=false, letter=false;
    for(char c:s) { if(c>='0' && c<='9') digit=true; else if(c>='A' && c<='Z') letter=true; else if(c!='/') return false; }
    return digit && letter;
}
std::string callsign(uint32_t n, bool portable) {
    if(n>nbasecall && n<=nbasecall+sizeof(groups)/sizeof(*groups)) return groups[n-nbasecall-1];
    if(n>=nbasecall) return {};
    char w[6];
    for(int i=5;i>=3;--i) { w[i]=alnum[n%27+10]; n/=27; }
    w[2]=alnum[n%10]; n/=10; w[1]=alnum[n%36]; n/=36;
    if(n>=37) return {};
    w[0]=alnum[n]; std::string s=trim(std::string(w,6));
    if(s.rfind("3D0",0)==0) s="3DA0"+s.substr(3);
    if(s.size()>1 && s[0]=='Q' && s[1]>='A' && s[1]<='Z') s="3X"+s.substr(1);
    if(portable) s+="/P";
    return validcall(s) ? s : std::string{};
}
std::string grid(int value) {
    if(value>=nbasegrid) return {};
    // JS8Call grid2deg / deg2grid inverse; Maidenhead four-character cell.
    int lon=179-value/180, lat=value%180;
    if(lon<0 || lon>=180 || lat<0 || lat>=180) return {};
    std::string s(4,' ');
    s[0]='A'+lon/10; s[2]='0'+lon%10;
    s[1]='A'+lat/10; s[3]='0'+lat%10;
    if(s[0]>'R' || s[1]>'R') return {};
    return s;
}
std::string compound(uint64_t packed) {
    if(!packed) return {};
    const int bases[11]={39,38,38,2,38,38,38,2,38,38,38};
    std::string s(11,' ');
    for(int i=10;i>=0;--i) {
        int digit=packed%bases[i]; packed/=bases[i];
        if(bases[i]==2) s[i]=digit?'/':' ';
        else s[i]=alnum[digit];
    }
    if(packed) return {};
    s.erase(std::remove(s.begin(),s.end(),' '),s.end());
    return validcall(s)?s:std::string{};
}
std::string latin1Utf8(const char *word) {
    std::string text;
    for (const unsigned char *p=reinterpret_cast<const unsigned char *>(word); *p; ++p) {
        if (*p < 0x80) text += static_cast<char>(*p);
        else { text += static_cast<char>(0xc0 | (*p >> 6)); text += static_cast<char>(0x80 | (*p & 0x3f)); }
    }
    return text;
}
std::string jsc(const std::vector<int> &b) {
    const uint32_t base[]={0,7,70,637,5740,51667,465010,4185097};
    std::string out;
    size_t pos=0;
    while(pos<b.size()) {
        uint64_t j=0; unsigned k=0;
        while(true) {
            if(pos+4>b.size() || k>=7) return {};
            int v=0; for(int t=0;t<4;t++) v=(v<<1)|b[pos++];
            if(v<7) {
                if(pos>=b.size()) return {};
                bool space=b[pos++];
                j=j*7+v+base[k];
                if(j>=262144 || !JSC::map[j].str) return {};
                out+=latin1Utf8(JSC::map[j].str);
                if(space) out+=' ';
                break;
            }
            j=j*9+(v-7); ++k;
        }
    }
    return out;
}
std::string huff(const std::vector<int> &bits) {
    static const std::pair<char,const char*> table[]={{' ',"01"},{'E',"100"},{'T',"1101"},{'A',"0011"},{'O',"11111"},{'I',"11100"},{'N',"10111"},{'S',"10100"},{'H',"00011"},{'R',"00000"},{'D',"111011"},{'L',"110011"},{'C',"110001"},{'U',"101101"},{'M',"101011"},{'W',"001011"},{'F',"001001"},{'G',"000101"},{'Y',"000011"},{'P',"1111011"},{'B',"1111001"},{'.',"1110100"},{'V',"1100101"},{'K',"1100100"},{'-',"1100001"},{'+',"1100000"},{'?',"1011001"},{'!',"1011000"},{'"',"1010101"},{'X',"1010100"},{'0',"0010101"},{'J',"0010100"},{'1',"0010001"},{'Q',"0010000"},{'2',"0001001"},{'Z',"0001000"},{'3',"0000101"},{'5',"0000100"},{'4',"11110101"},{'9',"11110100"},{'8',"11110001"},{'6',"11110000"},{'7',"11101011"},{'/',"11101010"}};
    std::string text, code;
    for(int bit:bits) {
        code+=char('0'+bit); bool prefix=false;
        for(auto [c, pattern]:table) {
            std::string p(pattern);
            if(p==code) {text+=c;code.clear();prefix=true;break;}
            if(p.rfind(code,0)==0) prefix=true;
        }
        if(!prefix) return {};
    }
    return code.empty()?text:std::string{};
}
std::string unpack(const std::string &raw,int type) {
    if(raw.size()!=12 || type<0 || type>7) return {};
    uint64_t hi=0; int tail=0;
    const std::string chars="0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz-+/? .";
    for(int i=0;i<12;i++) {
        auto p=chars.find(raw[i]); if(p==std::string::npos || p>=64) return {};
        if(i<10) hi=(hi<<6)|p;
        else if(i==10) {hi=(hi<<4)|(p>>2); tail=(p&3)<<6;}
        else tail|=p;
    }
    std::vector<int> bits(72);
    for(int i=0;i<64;i++) bits[i]=(hi>>(63-i))&1;
    for(int i=0;i<8;i++) bits[64+i]=(tail>>(7-i))&1;
    auto value=[&](int start,int count)->uint64_t {uint64_t v=0; for(int i=0;i<count;i++) v=(v<<1)|bits[start+i];return v;};
    int flag=value(0,3);
    if(type&4) {
        // JS8CallData is a transport header, not the 72-bit frame type.
        int last=71; while(last>=0 && bits[last]) --last;
        if(last<0) return {};
        return jsc(std::vector<int>(bits.begin(),bits.begin()+last));
    }
    if(flag>=4) {
        int last=71;while(last>=0 && bits[last]) --last;
        if(last<=2) return {};
        bool compressed=bits[1];
        std::vector<int> payload(bits.begin()+2,bits.begin()+last);
        return compressed?jsc(payload):huff(payload);
    }
    if(flag==3) {
        auto from=callsign(value(3,28),tail&128), to=callsign(value(31,28),tail&64);
        if(from.empty() || from=="<....>" || to.empty()) return {};
        int cmd=value(59,5), num=tail&63;
        std::string text=from+": "+to+commands[cmd];
        if(num) {
            char report[16];
            if(cmd==25 || cmd==29) {
                int snr=num-31;
                std::snprintf(report,sizeof report,snr>=0?" +%02d":" %03d",snr);
            } else {
                std::snprintf(report,sizeof report," %d",num-31);
            }
            text+=report;
        }
        return text;
    }
    if(flag>2) return {};
    auto call=compound(value(3,50)); if(call.empty()) return {};
    int extra=value(53,16), variant=value(69,3);
    if(flag==0) {
        auto g=grid(extra&0x7fff);
        static const char* cq[]={"CQ CQ CQ","CQ DX","CQ QRP","CQ CONTEST","CQ FIELD","CQ FD","CQ CQ","CQ"};
        std::string label=(extra&0x8000)?"@ALLCALL "+std::string(cq[variant]):"@HB HEARTBEAT";
        return call+": "+label+(g.empty()?"":" "+g);
    }
    std::string addition;
    if(extra<=nbasegrid) addition=grid(extra);
    else if(extra>=nusergrid && extra<32767) {
        int encoded=extra-nusergrid;
        if(encoded>255) return {};
        int command=encoded;
        int report=-1;
        if(encoded&128) {
            command=(encoded&64)?29:25;
            report=(encoded&63)-31;
        }
        if(command>31) return {};
        addition=commands[command];
        if(encoded&128) {
            char formatted[8];
            std::snprintf(formatted,sizeof formatted,report>=0?" +%02d":" %03d",report);
            addition+=formatted;
        }
    } else if(extra!=32767) return {};
    if(flag==2 && addition.empty()) return {};
    return call+(flag==1?": ":"")+addition;
}
}
extern "C" int qso2go_js8_unpack_frame(const char *raw,int type,float quality,char *out,int len) {
    if(!out || len<13 || !raw) return -1;
    std::string source(raw), text;
    if(quality>=0.17f) text=unpack(source,type);
    bool ok=!text.empty();
    if(!ok) text=source;
    if(static_cast<int>(text.size())>=len) { std::snprintf(out,len,"%s",source.c_str()); return 0; }
    std::snprintf(out,len,"%s",text.c_str());
    return ok?1:0;
}
