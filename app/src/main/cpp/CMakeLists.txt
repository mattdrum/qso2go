cmake_minimum_required(VERSION 3.22)
project(qrgft8 C CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(FT8 ${CMAKE_SOURCE_DIR}/../../../../third_party/ft8_lib)
set(JS8 ${CMAKE_SOURCE_DIR}/../../../../third_party/js8call-improved)

add_library(qrgft8 SHARED
    bridge_decode.c
    bridge_jni.c
    js8call_decode.cpp
    js8_frame_unpack.cpp
    ${JS8}/JS8_JSC/JSC_map.cpp
    ${JS8}/JS8_Mode/FrequencyTracker.cpp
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

target_include_directories(qrgft8 PRIVATE
    ${FT8}
    ${CMAKE_SOURCE_DIR}
    ${CMAKE_SOURCE_DIR}/qt_shim
    ${JS8}
    ${JS8}/JS8_Mode
    ${CMAKE_SOURCE_DIR}/../jniLibs/include
)
target_compile_definitions(qrgft8 PRIVATE HAVE_STPCPY)
target_compile_options(qrgft8 PRIVATE $<$<COMPILE_LANGUAGE:CXX>:-fexceptions -frtti>)
target_link_libraries(qrgft8 m ${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libfftw3f.so)
target_link_options(qrgft8 PRIVATE "-Wl,-z,max-page-size=16384")
