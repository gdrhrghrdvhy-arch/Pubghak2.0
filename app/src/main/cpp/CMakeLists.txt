cmake_minimum_required(VERSION 3.18.1)
project("cheat")

add_library(cheat SHARED
    cheat.cpp
)

target_include_directories(cheat PRIVATE
    ${CMAKE_SOURCE_DIR}/imgui
    ${CMAKE_SOURCE_DIR}
)

target_link_libraries(cheat
    EGL
    GLESv3
    android
    log
)
