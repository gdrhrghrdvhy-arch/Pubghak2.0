cmake_minimum_required(VERSION 3.18.1)
project("cheat")

add_library(cheat SHARED
    cheat.cpp
    # Исходники самого ImGui
    imgui/imgui.cpp
    imgui/imgui_draw.cpp
    imgui/imgui_tables.cpp
    imgui/imgui_widgets.cpp
    # Бэкенд для отрисовки (если он лежит в папке backends)
    imgui/backends/imgui_impl_opengl3.cpp
)

target_include_directories(cheat PRIVATE
    ${CMAKE_SOURCE_DIR}
    ${CMAKE_SOURCE_DIR}/imgui
    ${CMAKE_SOURCE_DIR}/imgui/backends
)

find_library(log-lib log)
find_library(android-lib android)

target_link_libraries(cheat
    ${log-lib}
    ${android-lib}
)
