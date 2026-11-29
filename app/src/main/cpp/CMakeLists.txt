cmake_minimum_required(VERSION 3.18.1)
project(tiffany_loader CXX)
set(CMAKE_CXX_STANDARD 17)

add_library(injector SHARED injector.cpp jni_bridge.cpp)
target_link_libraries(injector log dl)

add_library(cheat SHARED cheat.cpp imgui/imgui.cpp imgui/imgui_draw.cpp imgui/imgui_tables.cpp imgui/imgui_widgets.cpp imgui/backends/imgui_impl_opengl3.cpp)
target_include_directories(cheat PRIVATE ${CMAKE_CURRENT_SOURCE_DIR} ${CMAKE_CURRENT_SOURCE_DIR}/imgui ${CMAKE_CURRENT_SOURCE_DIR}/imgui/backends)
target_link_libraries(cheat android EGL GLESv3 log dl)
