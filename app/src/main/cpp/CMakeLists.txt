cmake_minimum_required(VERSION 3.22)
project(qso2goft8 C CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(FT8 ${CMAKE_SOURCE_DIR}/../../../../third_party/ft8mon)
set(FT4 ${CMAKE_SOURCE_DIR}/../../../../third_party/ft8_lib)
set(POCKETFFT ${CMAKE_SOURCE_DIR}/../../../../third_party/pocketfft)
set(JS8 ${CMAKE_SOURCE_DIR}/../../../../third_party/js8call-improved)

set(FLDIGI ${CMAKE_SOURCE_DIR}/../../../../third_party/fldigi)
set(TEXTMODE_SOURCES
    textmode_decoder.cc
    skimmer.cc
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

set(FT4_SOURCES
    ft4_bridge.c
    ${FT4}/common/monitor.c
    ${FT4}/fft/kiss_fft.c
    ${FT4}/fft/kiss_fftr.c
    ${FT4}/ft8/constants.c
    ${FT4}/ft8/crc.c
    ${FT4}/ft8/decode.c
    ${FT4}/ft8/ldpc.c
    ${FT4}/ft8/message.c
    ${FT4}/ft8/text.c
)
set_source_files_properties(${FT4_SOURCES} PROPERTIES
    COMPILE_OPTIONS "-O3"
    COMPILE_DEFINITIONS "ldpc_decode=qso2go_ft4_ldpc_decode"
)

add_library(qso2goft8 SHARED
    ${FT4_SOURCES}
    ${FT8_SOURCES}
    ${TEXTMODE_SOURCES}
    bridge_jni.c
    skimmer_jni.cc
    js8call_decode.cpp
    js8_frame_unpack.cpp
    ${JS8}/JS8_JSC/JSC_map.cpp
    ${JS8}/JS8_Mode/FrequencyTracker.cpp
)

target_include_directories(qso2goft8 PRIVATE
    ${FT8}
    ${FT4}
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

set(LIBUSB ${CMAKE_SOURCE_DIR}/../../../../third_party/libusb)
set(RTLSDR ${CMAKE_SOURCE_DIR}/../../../../third_party/rtl-sdr-blog)

add_library(usb-1.0 STATIC
    ${LIBUSB}/libusb/core.c
    ${LIBUSB}/libusb/descriptor.c
    ${LIBUSB}/libusb/hotplug.c
    ${LIBUSB}/libusb/io.c
    ${LIBUSB}/libusb/strerror.c
    ${LIBUSB}/libusb/sync.c
    ${LIBUSB}/libusb/os/linux_usbfs.c
    ${LIBUSB}/libusb/os/linux_netlink.c
    ${LIBUSB}/libusb/os/events_posix.c
    ${LIBUSB}/libusb/os/threads_posix.c
)
target_include_directories(usb-1.0 PUBLIC ${LIBUSB}/libusb
    PRIVATE ${LIBUSB}/android ${LIBUSB}/libusb/os)
target_compile_options(usb-1.0 PRIVATE -O2 -w)

add_library(rtlsdr STATIC
    ${RTLSDR}/src/librtlsdr.c
    ${RTLSDR}/src/tuner_e4k.c
    ${RTLSDR}/src/tuner_fc0012.c
    ${RTLSDR}/src/tuner_fc0013.c
    ${RTLSDR}/src/tuner_fc2580.c
    ${RTLSDR}/src/tuner_r82xx.c
)
target_include_directories(rtlsdr PUBLIC ${RTLSDR}/include)
target_compile_definitions(rtlsdr PUBLIC rtlsdr_STATIC PRIVATE DETACH_KERNEL_DRIVER)
target_compile_options(rtlsdr PRIVATE -O2 -w)
target_link_libraries(rtlsdr PRIVATE usb-1.0)

set(MIRISDR ${CMAKE_SOURCE_DIR}/../../../../third_party/libmirisdr-6)
add_library(mirisdr STATIC ${MIRISDR}/src/libmirisdr.c)
target_include_directories(mirisdr PUBLIC ${MIRISDR}/include PRIVATE ${MIRISDR}/src)
target_compile_definitions(mirisdr PUBLIC mirisdr_STATIC)
target_compile_options(mirisdr PRIVATE -O2 -w)
target_link_libraries(mirisdr PRIVATE usb-1.0)

add_library(qso2gosdr SHARED
    sdr/mirisdr_source.c
    sdr/iq_correct.c
    sdr/iq_description.c
    sdr/iq_ddc.c
    sdr/iq_demod.c
    sdr/rtl_config_plan.c
    sdr/rtlsdr_source.c
    sdr/usb_sdr_jni.c
)
target_compile_options(qso2gosdr PRIVATE -O2)
target_link_libraries(qso2gosdr PRIVATE rtlsdr mirisdr usb-1.0 log m Threads::Threads)
target_link_options(qso2gosdr PRIVATE "-Wl,-z,max-page-size=16384")
