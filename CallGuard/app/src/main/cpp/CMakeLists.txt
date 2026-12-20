cmake_minimum_required(VERSION 3.10)
project(callguard_speech)

# The on-device speech engine (whisper.cpp, MIT licence) built for plain Armv8, so it runs on
# every 64-bit Android phone, old or new. The engine picks up faster instructions where it can.
set(CMAKE_CXX_STANDARD 17)
set(W ${CMAKE_SOURCE_DIR}/whisper)
find_library(LOG_LIB log)
# Keep build-machine folder names out of the app.
add_compile_options(-ffile-prefix-map=${CMAKE_SOURCE_DIR}=src -ffile-prefix-map=${CMAKE_BINARY_DIR}=build -ffile-prefix-map=${ANDROID_NDK}=ndk)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
include(FetchContent)

add_library(speech SHARED ${W}/src/whisper.cpp ${CMAKE_SOURCE_DIR}/cg_speech.c)
target_compile_definitions(speech PUBLIC GGML_USE_CPU)
if (NOT ${CMAKE_BUILD_TYPE} STREQUAL "Debug")
    target_compile_options(speech PRIVATE -O3 -fvisibility=hidden -fvisibility-inlines-hidden -ffunction-sections -fdata-sections)
    target_link_options(speech PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL -flto)
endif ()
FetchContent_Declare(ggml SOURCE_DIR ${W}/ggml)
FetchContent_MakeAvailable(ggml)
target_link_libraries(speech ${LOG_LIB} android ggml)

include_directories(${W} ${W}/src ${W}/include ${W}/ggml/include ${W}/ggml/src ${W}/ggml/src/ggml-cpu)
