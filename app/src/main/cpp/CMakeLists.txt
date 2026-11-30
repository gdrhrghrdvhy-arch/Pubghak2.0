cmake_minimum_required(VERSION 3.18.1)
project("cheat")

add_library(cheat SHARED
    cheat.cpp
    stb_image.h
)

target_include_directories(cheat PRIVATE
    ${CMAKE_SOURCE_DIR}
    ${CMAKE_SOURCE_DIR}/imgui
)

find_library(log-lib log)
find_library(android-lib android)
find_library(EGL-lib EGL)
find_library(GLESv3-lib GLESv3)

target_link_libraries(cheat
    ${log-lib}
    ${android-lib}
    ${EGL-lib}
    ${GLESv3-lib}
)
