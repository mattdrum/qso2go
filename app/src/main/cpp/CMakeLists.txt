cmake_minimum_required(VERSION 3.22)
project(qso2goft8 C CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(FT8 ${CMAKE_SOURCE_DIR}/../../../../third_party/ft8mon)
set(POCKETFFT ${CMAKE_SOURCE_DIR}/../../../../third_party/pocketfft)
set(JS8 ${CMAKE_SOURCE_DIR}/../../../../third_party/js8call-improved)

set(FLDIGI ${CMAKE_SOURCE_DIR}/../../../../third_party/fldigi)
set(TEXTMODE_SOURCES
    textmode_decoder.cc
    ${FLDIGI}/cw.cxx
    ${FLDIGI}/morse.cxx
    ${FLDIGI}/psk.cxx
    ${FLDIGI}/pskcoeff.cxx
    ${FLDIGI}/pskvaricode.cxx
    ${FLDIGI}/viterbi.cxx
)
set_source_files_properties(${TEXTMODE_SOURCES} PROPERTIES COMPILE_OPTIONS "-O3")

set(FT8_SOURCES
    ft8mon_bridge.cc
    ft8_message_filter.cc
    ${FT8}/ft8.cc
    ${FT8}/fft.cc
    ${FT8}/libldpc.c
    ${FT8}/osd.cc
    ${FT8}/unpack.cc
    ${FT8}/util.cc
)
set_source_files_properties(${FT8_SOURCES} PROPERTIES COMPILE_OPTIONS "-O3")

add_library(qso2goft8 SHARED
    ${FT8_SOURCES}
    ${TEXTMODE_SOURCES}
    bridge_jni.c
    js8call_decode.cpp
    js8_frame_unpack.cpp
    ${JS8}/JS8_JSC/JSC_map.cpp
    ${JS8}/JS8_Mode/FrequencyTracker.cpp
)

target_include_directories(qso2goft8 PRIVATE
    ${FT8}
    ${POCKETFFT}
    ${FLDIGI}
    ${CMAKE_SOURCE_DIR}
    ${CMAKE_SOURCE_DIR}/qt_shim
    ${JS8}
    ${JS8}/JS8_Mode
    ${CMAKE_SOURCE_DIR}/../jniLibs/include
)
target_compile_definitions(qso2goft8 PRIVATE HAVE_STPCPY)
target_compile_options(qso2goft8 PRIVATE $<$<COMPILE_LANGUAGE:CXX>:-fexceptions -frtti>)
find_package(Threads REQUIRED)
target_link_libraries(qso2goft8 Threads::Threads m ${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libfftw3f.so)
target_link_options(qso2goft8 PRIVATE "-Wl,-z,max-page-size=16384")
