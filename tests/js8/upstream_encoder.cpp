// Extracted verbatim from pinned JS8Call JS8.cpp (GPL-3.0).
// Only Qt-free encoder dependencies retained; see third_party/js8call/README.md.
#include <array>
#include <algorithm>
#include <cstdint>
#include <limits>
#include <string_view>
#include <stdexcept>
#include <iostream>
#include <cstring>
#include <boost/crc.hpp>
namespace JS8 { namespace Costas { using Array = std::array<std::array<int,7>,3>; } }
namespace {
    constexpr std::string_view alphabet = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz-+";

    static_assert(alphabet.size() == 64);

    // Function that either translates valid JS8 message characters to their
    // corresponding 6-bit word value, or throws. This will end up doing a
    // direct index operation into a 256-byte table, the creation of which
    // must be constexpr under C++17.

    constexpr auto alphabetWord = []()
    {
        constexpr std::uint8_t invalid = 0xff;

        constexpr auto words = []()
        { 
            std::array<std::uint8_t, 256> words{};
            
            for (auto & word : words) word = invalid;

            for (std::size_t i = 0; i < alphabet.size(); ++i)
            {
                words[static_cast<std::uint8_t>(alphabet[i])] = static_cast<std::uint8_t>(i);
            }

            return words;
        }();
        
        return [words](char const value)
        {
            if (auto const word  = words[value];
                           word != invalid)
            {
                return word;
            }

            throw std::runtime_error("Invalid character in message");
        };
    }();

    // Sanity check key bounds of the 6-bit encoding table.

    static_assert(alphabetWord('0') == 0);
    static_assert(alphabetWord('A') == 10);
    static_assert(alphabetWord('a') == 36);
    static_assert(alphabetWord('-') == 62);
    static_assert(alphabetWord('+') == 63);

    template <typename T>
    std::uint16_t
    CRC12(T const & range)
    {
        return boost::augmented_crc<12, 0xc06>(range.data(),
                                               range.size()) ^ 42;
    }

    constexpr auto parity = []()
    {
        constexpr std::size_t Rows = 87;
        constexpr std::size_t Cols = 87;

        using                 ElementType = std::uint64_t;
        constexpr std::size_t ElementSize = std::numeric_limits<ElementType>::digits;

        constexpr auto matrix = []()
        {
            constexpr std::array<std::string_view, Rows> Data =
            {
                "23bba830e23b6b6f50982e", "1f8e55da218c5df3309052", "ca7b3217cd92bd59a5ae20",
                "56f78313537d0f4382964e", "6be396b5e2e819e373340c", "293548a138858328af4210",
                "cb6c6afcdc28bb3f7c6e86", "3f2a86f5c5bd225c961150", "849dd2d63673481860f62c",
                "56cdaec6e7ae14b43feeee", "04ef5cfa3766ba778f45a4", "c525ae4bd4f627320a3974",
                "41fd9520b2e4abeb2f989c", "7fb36c24085a34d8c1dbc4", "40fc3e44bb7d2bb2756e44",
                "d38ab0a1d2e52a8ec3bc76", "3d0f929ef3949bd84d4734", "45d3814f504064f80549ae",
                "f14dbf263825d0bd04b05e", "db714f8f64e8ac7af1a76e", "8d0274de71e7c1a8055eb0",
                "51f81573dd4049b082de14", "d8f937f31822e57c562370", "b6537f417e61d1a7085336",
                "ecbd7c73b9cd34c3720c8a", "3d188ea477f6fa41317a4e", "1ac4672b549cd6dba79bcc",
                "a377253773ea678367c3f6", "0dbd816fba1543f721dc72", "ca4186dd44c3121565cf5c",
                "29c29dba9c545e267762fe", "1616d78018d0b4745ca0f2", "fe37802941d66dde02b99c",
                "a9fa8e50bcb032c85e3304", "83f640f1a48a8ebc0443ea", "3776af54ccfbae916afde6",
                "a8fc906976c35669e79ce0", "f08a91fb2e1f78290619a8", "cc9da55fe046d0cb3a770c",
                "d36d662a69ae24b74dcbd8", "40907b01280f03c0323946", "d037db825175d851f3af00",
                "1bf1490607c54032660ede", "0af7723161ec223080be86", "eca9afa0f6b01d92305edc",
                "7a8dec79a51e8ac5388022", "9059dfa2bb20ef7ef73ad4", "6abb212d9739dfc02580f2",
                "f6ad4824b87c80ebfce466", "d747bfc5fd65ef70fbd9bc", "612f63acc025b6ab476f7c",
                "05209a0abb530b9e7e34b0", "45b7ab6242b77474d9f11a", "6c280d2a0523d9c4bc5946",
                "f1627701a2d692fd9449e6", "8d9071b7e7a6a2eed6965e", "bf4f56e073271f6ab4bf80",
                "c0fc3ec4fb7d2bb2756644", "57da6d13cb96a7689b2790", "a9fa2eefa6f8796a355772",
                "164cc861bdd803c547f2ac", "cc6de59755420925f90ed2", "a0c0033a52ab6299802fd2",
                "b274db8abd3c6f396ea356", "97d4169cb33e7435718d90", "81cfc6f18c35b1e1f17114",
                "481a2a0df8a23583f82d6c", "081c29a10d468ccdbcecb6", "2c4142bf42b01e71076acc",
                "a6573f3dc8b16c9d19f746", "c87af9a5d5206abca532a8", "012dee2198eba82b19a1da",
                "b1ca4ea2e3d173bad4379c", "b33ec97be83ce413f9acc8", "5b0f7742bca86b8012609a",
                "37d8e0af9258b9e8c5f9b2", "35ad3fb0faeb5f1b0c30dc", "6114e08483043fd3f38a8a",
                "cd921fdf59e882683763f6", "95e45ecd0135aca9d6e6ae", "2e547dd7a05f6597aac516",
                "14cd0f642fc0c5fe3a65ca", "3a0a1dfd7eee29c2e827e0", "c8b5dffc335095dcdcaf2a",
                "3dd01a59d86310743ec752", "8abdb889efbe39a510a118", "3f231f212055371cf3e2a2"
            };

            constexpr std::size_t                 Total = (Rows * Cols + ElementSize - 1);
            constexpr std::size_t                 Count = Total / ElementSize;
            constexpr std::array<std::uint8_t, 4> Masks = {0x8, 0x4, 0x2, 0x1};

            std::array<ElementType, Count> data{};

            for (std::size_t row = 0; row < Rows; ++row)
            {
                std::size_t col = 0;

                for (auto const c : Data[row])
                {
                    std::uint8_t const value = (c >= '0' && c <= '9') ? c - '0' :
                                               (c >= 'a' && c <= 'f') ? c - 'a' + 10 :
                                               (c >= 'A' && c <= 'F') ? c - 'A' + 10 : throw "Invalid hex";

                    for (auto const mask : Masks)
                    {
                        if (col >= Cols) break;
                        if (value & mask)
                        {
                            auto const index = row * Cols + col;
                            data[index / ElementSize] |= (ElementType(1) << (index % ElementSize));
                        }
                        ++col;
                    }
                }
            }
            return data;
        }();

        return [matrix](std::size_t const row,
                        std::size_t const col)
        {
            auto const index = row * Cols + col;
            return (matrix[index / ElementSize] >>
                          (index % ElementSize)) & 1;
        };
    }();
}


namespace JS8 {
    void
    encode(int           const   type,
           Costas::Array const & costas,
           const char  * const   message,
           int         * const   tones)
    {
        // Our initial goal here is an 87-bit message, for which a std::bitset
        // would be the obvious choice, but we've got to compute a checksum of
        // the first 75 bits; thus, an array instead.
        //
        // Message structure:
        //
        //     +----------+----------+----------+
        //     |          |          |  72 bits |  12 6-bit words
        //     |          |          +==========+
        //     |          | 87 bits  |   3 bits |  Frame type
        //     | 11 bytes |          +==========+
        //     |          |          |  12 bits |  12-bit BE checksum
        //     |          |----------+==========+
        //     |          |  1 bit   |   1 bit  |  Leftover bit in array
        //     +----------+----------+==========+

        std::array<std::uint8_t, 11> bytes = {};

        // Convert the 12 characters we've been handed to 6-bit words and pack
        // them into the byte array, 4 characters, 24 bits at a time, into the
        // 9 bytes [0,8], 72 bits total. Throws if handed an invalid character.
        
        for (int i = 0, j = 0; i < 12; i += 4, j += 3)
        {
            std::uint32_t words = (alphabetWord(message[i    ]) << 18) |
                                  (alphabetWord(message[i + 1]) << 12) |
                                  (alphabetWord(message[i + 2]) <<  6) |
                                   alphabetWord(message[i + 3]);

            bytes[j    ] = words >> 16;
            bytes[j + 1] = words >>  8;
            bytes[j + 2] = words;
        }

        // The bottom 3 bits of type are the frame type; these go into the
        // next 3 bits in the byte array, i.e., the first 3 bits of byte 9,
        // after which we'll be at 75 bits in total.

        bytes[9] = (type & 0b111) << 5;
        
        // We now need to compute the augmented CRC-12 of the complete
        // byte array, including the trailing zero bits that we've not
        // set yet.

        auto const crc = CRC12(bytes);
            
        // That CRC needs to occupy the next 12 bits of the array, i.e.,
        // the final 5 bits of byte 9, and the first 7 bits of byte 10.

        bytes[9] |= (crc >> 7) & 0x1F;
        bytes[10] = (crc & 0x7F) << 1;

        // That's it for our 87-bit message; we're now going to turn it
        // into two blocks of 29 3-bit words, which will in turn become
        // tones, the first block being parity for the second, bracketed
        // by the Costas arrays.
        //
        // Output structure:
        //
        //     +----------+----------+
        //     |          |  7 bytes |  Costas array A
        //     |          +==========+
        //     |          | 29 bytes |  Parity data
        //     |          +==========+
        //     | 79 bytes |  7 bytes |  Costas array B
        //     |          +==========+
        //     |          | 29 bytes |  Output data
        //     |          +==========+
        //     |          |  7 bytes |  Costas array C
        //     +----------+==========+

        auto costasData = tones;
        auto parityData = tones + 7;
        auto outputData = tones + 43;

        // Output the 3 Costas arrays at offsets 0, 36, and 72.

        for (auto const & array : costas)
        {
            std::copy(array.begin(), array.end(), costasData);
            costasData += 36;
        }

        // Our 87 bits are going to be morphed into two sets of 29 3-bit
        // words, the first one parity for the second; we're going to do
        // this in parallel.

        std::size_t  outputBits  = 0;
        std::size_t  outputByte  = 0;
        std::uint8_t outputMask  = 0x80;
        std::uint8_t outputWord  = 0;
        std::uint8_t parityWord  = 0;
        
        for (std::size_t i = 0; i < 87; ++i)
        {
            // Compute parity for the current bit; inputs for parity computation
            // are the corresponding parity matrix row and each bit in the message;
            // the parity matrix row, referenced by `i`, contains 87 boolean values.
            // Each `true` value defines a message bit that must be summed, modulo
            // 2, to produce the parity check bit for the bit we're working on now.
            //
            // In short, if the parity matrix bit `(i, j)` and the message bit `j`
            // are both set, then we add 1 to the parity bits accumulator. If, after
            // processing all message bits the accumulated result is odd, then the
            // parity bit should be set for the current bit.

            std::size_t  parityBits = 0;
            std::size_t  parityByte = 0;
            std::uint8_t parityMask = 0x80;
            
            for (std::size_t j = 0; j < 87; ++j)
            {
                parityBits += parity(i, j) && (bytes[parityByte] & parityMask);
                parityMask  = (parityMask == 1) ? (++parityByte, 0x80) : (parityMask >> 1);
            }
            
            // Accumulate the parity and output bits; this is the point at which
            // we perform the modulo 2 operation on the summed parity bits.

            parityWord = (parityWord << 1) | (parityBits & 1);
            outputWord = (outputWord << 1) | ((bytes[outputByte] & outputMask) != 0);
            outputMask = (outputMask == 1) ? (++outputByte, 0x80) : (outputMask >> 1);
            
            // If we're at a 3-bit boundary, output the words and reset.

            if (++outputBits == 3)
            {
                *parityData++ = parityWord;
                *outputData++ = outputWord;
                parityWord    = 0;
                outputWord    = 0;
                outputBits    = 0;
            }
        }
    }
}
int main(int argc, char **argv) {
 if(argc < 3 || argc > 4) return 2;
 JS8::Costas::Array original{{{{4,2,5,6,1,3,0}},{{4,2,5,6,1,3,0}},{{4,2,5,6,1,3,0}}}};
 JS8::Costas::Array modified{{{{0,6,2,3,5,4,1}},{{1,5,0,2,3,6,4}},{{2,5,0,6,4,1,3}}}};
 const char *speed = argc == 4 ? argv[3] : "Normal";
 bool other = std::strcmp(speed, "Normal") != 0;
 if(other && std::strcmp(speed, "Fast") && std::strcmp(speed, "Turbo")
    && std::strcmp(speed, "Slow") && std::strcmp(speed, "Ultra")) return 2;
 int tones[79]; JS8::encode(std::stoi(argv[1]), other ? modified : original, argv[2], tones);
 for(int t:tones) std::cout << t; std::cout << "\n";
}
