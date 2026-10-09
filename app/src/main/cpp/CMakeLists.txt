cmake_minimum_required(VERSION 3.22)
project(qrgft8 C)

set(FT8 ${CMAKE_SOURCE_DIR}/../../../../third_party/ft8_lib)

add_library(qrgft8 SHARED
    bridge_decode.c
    bridge_jni.c
    js8_decode.c
    ${FT8}/ft8/constants.c
    ${FT8}/ft8/crc.c
    ${FT8}/ft8/decode.c
    ${FT8}/ft8/encode.c
    ${FT8}/ft8/ldpc.c
    ${FT8}/ft8/message.c
    ${FT8}/ft8/text.c
    ${FT8}/common/monitor.c
    ${FT8}/common/wave.c
    ${FT8}/fft/kiss_fft.c
    ${FT8}/fft/kiss_fftr.c
)

target_include_directories(qrgft8 PRIVATE ${FT8})
target_compile_definitions(qrgft8 PRIVATE HAVE_STPCPY)
target_link_libraries(qrgft8 m)
target_link_options(qrgft8 PRIVATE "-Wl,-z,max-page-size=16384")
