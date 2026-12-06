cmake_minimum_required(VERSION 3.22)
project(vrspeex C)
set(SPEEX ${CMAKE_CURRENT_SOURCE_DIR}/speexdsp-1.2.1)
add_library(vrspeex SHARED ${SPEEX}/libspeexdsp/preprocess.c ${SPEEX}/libspeexdsp/mdf.c ${SPEEX}/libspeexdsp/fftwrap.c ${SPEEX}/libspeexdsp/filterbank.c ${SPEEX}/libspeexdsp/smallft.c speex_jni.c)
target_include_directories(vrspeex PRIVATE ${SPEEX}/include ${SPEEX}/libspeexdsp)
if(NOT ANDROID)
 find_package(JNI REQUIRED)
 target_include_directories(vrspeex PRIVATE ${JNI_INCLUDE_DIRS})
endif()
target_compile_definitions(vrspeex PRIVATE FLOATING_POINT USE_SMALLFT EXPORT=)
target_link_libraries(vrspeex m)
if(ANDROID)
 target_link_options(vrspeex PRIVATE -Wl,-z,max-page-size=16384)
endif()

add_library(vrloudness SHARED libebur128-1.2.6/ebur128.c ${SPEEX}/libspeexdsp/resample.c loudness/loudness_jni.c)
target_include_directories(vrloudness PRIVATE libebur128-1.2.6 ${SPEEX}/include/speex ${SPEEX}/libspeexdsp)
target_compile_definitions(vrloudness PRIVATE FLOATING_POINT OUTSIDE_SPEEX RANDOM_PREFIX=vr_analysis)
target_link_libraries(vrloudness m)
if(NOT ANDROID)
 target_include_directories(vrloudness PRIVATE ${JNI_INCLUDE_DIRS})
endif()
if(ANDROID)
 target_link_options(vrloudness PRIVATE -Wl,-z,max-page-size=16384)
endif()

# Pinned Xiph releases, full licenses retained. No decoder/tool executable is linked.
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(INSTALL_DOCS OFF CACHE BOOL "" FORCE)
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)
add_subdirectory(libogg-1.3.6 EXCLUDE_FROM_ALL)
set(VORBIS_DIR ${CMAKE_CURRENT_SOURCE_DIR}/libvorbis-1.3.7)
file(GLOB VR_VORBIS_SOURCES ${VORBIS_DIR}/lib/*.c)
list(FILTER VR_VORBIS_SOURCES EXCLUDE REGEX "/(vorbisfile|psytune|tone|barkmel)\\.c$")
add_library(vrvorbis SHARED vorbis_jni.c ${VR_VORBIS_SOURCES})
target_include_directories(vrvorbis PRIVATE ${VORBIS_DIR}/include ${VORBIS_DIR}/lib)
target_link_libraries(vrvorbis PRIVATE ogg m)
if(NOT ANDROID)
 target_include_directories(vrvorbis PRIVATE ${JNI_INCLUDE_DIRS})
endif()
if(ANDROID)
 target_link_options(vrvorbis PRIVATE -Wl,-z,max-page-size=16384)
endif()

# Pinned legacy WebRTC NSx scalar 8/16k only, not high-rate filterbank processing.
add_library(vrwebrtc SHARED webrtc_jni.c
 webrtc-nsx/webrtc/modules/audio_processing/ns/noise_suppression_x.c
 webrtc-nsx/webrtc/modules/audio_processing/ns/nsx_core.c
 webrtc-nsx/webrtc/modules/audio_processing/ns/nsx_core_c.c
 webrtc-nsx/webrtc/common_audio/signal_processing/splitting_filter.c
 webrtc-nsx/webrtc/common_audio/signal_processing/real_fft.c
 webrtc-nsx/webrtc/common_audio/signal_processing/complex_fft.c
 webrtc-nsx/webrtc/common_audio/signal_processing/complex_bit_reverse.c
 webrtc-nsx/webrtc/common_audio/signal_processing/division_operations.c
 webrtc-nsx/webrtc/common_audio/signal_processing/spl_init.c
 webrtc-nsx/webrtc/common_audio/signal_processing/copy_set_operations.c
 webrtc-nsx/webrtc/common_audio/signal_processing/energy.c
 webrtc-nsx/webrtc/common_audio/signal_processing/spl_sqrt.c
 webrtc-nsx/webrtc/common_audio/signal_processing/spl_sqrt_floor.c
 webrtc-nsx/webrtc/common_audio/signal_processing/get_scaling_square.c
 webrtc-nsx/webrtc/common_audio/signal_processing/min_max_operations.c
 webrtc-nsx/webrtc/common_audio/signal_processing/cross_correlation.c
 webrtc-nsx/webrtc/common_audio/signal_processing/downsample_fast.c
 webrtc-nsx/webrtc/common_audio/signal_processing/vector_scaling_operations.c
)
target_include_directories(vrwebrtc PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/webrtc-nsx)
target_compile_definitions(vrwebrtc PRIVATE WEBRTC_POSIX NDEBUG)
target_link_libraries(vrwebrtc m)
if(NOT ANDROID)
 target_include_directories(vrwebrtc PRIVATE ${JNI_INCLUDE_DIRS})
 target_link_libraries(vrwebrtc pthread)
else()
 target_link_options(vrwebrtc PRIVATE -Wl,-z,max-page-size=16384)
endif()
