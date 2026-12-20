cmake_minimum_required(VERSION 3.22.1)
project(hypergo_native LANGUAGES CXX)

add_library(hypergo_native SHARED
    hypergo_native_init.cpp
)

target_compile_features(hypergo_native PRIVATE cxx_std_20)

target_compile_options(hypergo_native PRIVATE
    -O2
    -Wall
    -Wextra
    -Werror
    -Wno-unused-parameter
    -fvisibility=hidden
    -fno-exceptions
    -fno-rtti
    -ffunction-sections
    -fdata-sections
)

# 16 KB page alignment for Android 15/16/17 (minSdk 35 / targetSdk 37) and minimal symbol surface
target_link_options(hypergo_native PRIVATE
    -Wl,--gc-sections
    -Wl,--exclude-libs,ALL
    -Wl,-z,max-page-size=16384
)

find_library(LOG_LIB log)
find_library(DL_LIB dl)
find_library(BINDER_NDK_LIB binder_ndk)

target_link_libraries(hypergo_native PRIVATE
    ${LOG_LIB}
    ${DL_LIB}
    ${BINDER_NDK_LIB}
)
