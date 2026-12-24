cmake_minimum_required(VERSION 3.22.1)
project("nativeaudio")

add_library(
    nativeaudio
    SHARED
    native-audio.cpp
)

find_library(log-lib log)

target_link_libraries(
    nativeaudio
    ${log-lib}
)
