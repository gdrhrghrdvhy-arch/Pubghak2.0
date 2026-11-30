cmake_minimum_required(VERSION 3.18.1)
project("cheat")

add_library(cheat SHARED cheat.cpp)

target_include_directories(cheat PRIVATE
    ${CMAKE_SOURCE_DIR}
    ${CMAKE_SOURCE_DIR}/imgui
)

find_library(log-lib log)
find_library(android-lib android)

target_link_libraries(cheat
    ${log-lib}
    ${android-lib}
)
