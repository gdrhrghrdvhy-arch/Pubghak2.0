#include <jni.h>
#include <android/log.h>
#include <unistd.h>
#include <sys/mman.h>
#include <cstring>
#include <cstdio>
#include <cmath>
#include <thread>
#include <atomic>

#include "imgui.h"
#include "imgui_impl_opengl3.h"
#include "offsets.h"

#define LOG_TAG "TiffanyCheat"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

// --- Глобальные настройки ---
bool showMenu = false;

bool esp_players = false;
bool esp_items = false;
bool esp_box = true;
bool esp_name = false;
bool esp_health = false;
bool esp_distance = false;
bool esp_line = false;
float esp_item_radius = 3000.0f;

bool speed_crouch = false;
float speed_value = 900.0f;
bool long_arm = false;
float long_arm_value = 3000.0f;

// --- Утилиты для работы с памятью (примерные, подставь свои) ---
template <typename T>
T read_mem(uintptr_t addr) {
    return *reinterpret_cast<T*>(addr);
}

template <typename T>
void write_mem(uintptr_t addr, T val) {
    *reinterpret_cast<T*>(addr) = val;
}

// Функция WorldToScreen (примерная, используй свою)
bool w2s(Vec3 world, float matrix[16], int screenW, int screenH, Vec2& screen) {
    float clipX = world.x * matrix[0] + world.y * matrix[4] + world.z * matrix[8] + matrix[12];
    float clipY = world.x * matrix[1] + world.y * matrix[5] + world.z * matrix[9] + matrix[13];
    float clipW = world.x * matrix[3] + world.y * matrix[7] + world.z * matrix[11] + matrix[15];

    if (clipW < 0.001f) return false;

    float ndcX = clipX / clipW;
    float ndcY = clipY / clipW;

    screen.x = (screenW / 2.0f) * (ndcX + 1.0f);
    screen.y = (screenH / 2.0f) * (1.0f - ndcY);

    return screen.x >= 0 && screen.x <= screenW && screen.y >= 0 && screen.y <= screenH;
}

// --- Стиль JARVIS ---
void ApplyJarvisStyle() {
    ImGuiStyle& style = ImGui::GetStyle();
    style.Colors[ImGuiCol_WindowBg] = ImVec4(0.05f, 0.15f, 0.05f, 1.0f);
    style.Colors[ImGuiCol_TitleBg] = ImVec4(0.0f, 0.3f, 0.0f, 1.0f);
    style.Colors[ImGuiCol_TitleBgActive] = ImVec4(0.0f, 0.4f, 0.0f, 1.0f);
    style.Colors[ImGuiCol_Tab] = ImVec4(0.0f, 0.5f, 0.0f, 1.0f);
    style.Colors[ImGuiCol_TabHovered] = ImVec4(0.0f, 0.7f, 0.0f, 1.0f);
    style.Colors[ImGuiCol_TabActive] = ImVec4(0.0f, 0.6f, 0.0f, 1.0f);
    style.Colors[ImGuiCol_CheckMark] = ImVec4(0.0f, 1.0f, 0.0f, 1.0f);
    style.Colors[ImGuiCol_FrameBg] = ImVec4(0.0f, 0.2f, 0.0f, 1.0f);
    style.Colors[ImGuiCol_FrameBgHovered] = ImVec4(0.0f, 0.3f, 0.0f, 1.0f);
    style.Colors[ImGuiCol_FrameBgActive] = ImVec4(0.0f, 0.4f, 0.0f, 1.0f);
    style.Colors[ImGuiCol_Button] = ImVec4(0.0f, 0.4f, 0.0f, 1.0f);
    style.Colors[ImGuiCol_ButtonHovered] = ImVec4(0.0f, 0.6f, 0.0f, 1.0f);
    style.Colors[ImGuiCol_ButtonActive] = ImVec4(0.0f, 0.5f, 0.0f, 1.0f);
    style.Colors[ImGuiCol_Header] = ImVec4(0.0f, 0.4f, 0.0f, 1.0f);
    style.Colors[ImGuiCol_HeaderHovered] = ImVec4(0.0f, 0.6f, 0.0f, 1.0f);
    style.Colors[ImGuiCol_HeaderActive] = ImVec4(0.0f, 0.5f, 0.0f, 1.0f);
    style.WindowRounding = 5.0f;
    style.FrameRounding = 3.0f;
    style.TabRounding = 3.0f;
}

// --- Отрисовка меню и кружка ---
void RenderMenu() {
    // 1. Меню
    if (showMenu) {
        ApplyJarvisStyle();
        ImGui::SetNextWindowSize(ImVec2(500, 350), ImGuiCond_FirstUseEver);
        ImGui::Begin("JARVIS | 4.6.0", &showMenu, ImGuiWindowFlags_NoCollapse);
        
        if (ImGui::BeginTabBar("Tabs")) {
            // ВКЛАДКА ESP
            if (ImGui::BeginTabItem("ESP")) {
                ImGui::Columns(2, "esp_cols", false);
                
                ImGui::Checkbox("ESP Игроков", &esp_players);
                ImGui::Checkbox("ESP Предметов", &esp_items);
                
                ImGui::NextColumn();
                
                ImGui::SliderFloat("Радиус лута", &esp_item_radius, 500.0f, 5000.0f, "%.0f m");
                
                ImGui::Columns(1);
                ImGui::Separator();
                
                ImGui::Text("Настройки игроков:");
                ImGui::Checkbox("Бокс", &esp_box);
                ImGui::SameLine();
                ImGui::Checkbox("Имя", &esp_name);
                ImGui::SameLine();
                ImGui::Checkbox("Здоровье", &esp_health);
                
                ImGui::Checkbox("Дистанция", &esp_distance);
                ImGui::SameLine();
                ImGui::Checkbox("Линия", &esp_line);
                
                ImGui::EndTabItem();
            }
            
            // ВКЛАДКА MOVEMENT
            if (ImGui::BeginTabItem("MOVEMENT")) {
                ImGui::Checkbox("Speed Crouch", &speed_crouch);
                if (speed_crouch) {
                    ImGui::SameLine();
                    ImGui::SetNextItemWidth(150);
                    ImGui::SliderFloat("##speed", &speed_value, 300.0f, 900.0f, "%.0f");
                }
                
                ImGui::Spacing();
                
                ImGui::Checkbox("Long Arm", &long_arm);
                if (long_arm) {
                    ImGui::SameLine();
                    ImGui::SetNextItemWidth(150);
                    ImGui::SliderFloat("##longarm", &long_arm_value, 1000.0f, 5000.0f, "%.0f");
                }
                
                ImGui::EndTabItem();
            }
            
            ImGui::EndTabBar();
        }
        ImGui::End();
    }

    // 2. Кружок (без текста)
    ImGui::SetNextWindowPos(ImVec2(100, 100), ImGuiCond_Once);
    ImGui::SetNextWindowSize(ImVec2(60, 60));
    ImGui::Begin("JarvisCircle", nullptr, ImGuiWindowFlags_NoTitleBar | ImGuiWindowFlags_NoResize | ImGuiWindowFlags_NoScrollbar | ImGuiWindowFlags_NoCollapse | ImGuiWindowFlags_NoBackground);
    
    ImVec2 windowPos = ImGui::GetWindowPos();
    ImVec2 center = ImVec2(windowPos.x + 30, windowPos.y + 30);
    
    // Зелёный круг
    ImGui::GetWindowDrawList()->AddCircleFilled(center, 30, IM_COL32(0, 255, 0, 255));
    
    // Невидимая кнопка для кликов и перетаскивания
    ImGui::SetCursorScreenPos(ImVec2(windowPos.x, windowPos.y));
    ImGui::InvisibleButton("circleBtn", ImVec2(60, 60));
    
    if (ImGui::IsItemClicked()) {
        showMenu = !showMenu;
        if (showMenu) ImGui::SetWindowFocus("JARVIS | 4.6.0");
    }
    
    if (ImGui::IsItemActive() && ImGui::IsMouseDragging(0)) {
        ImVec2 delta = ImGui::GetIO().MouseDelta;
        ImGui::SetWindowPos(ImVec2(windowPos.x + delta.x, windowPos.y + delta.y));
    }
    
    ImGui::End();
}

// --- Основная логика чита ---
void CheatLoop() {
    while (true) {
        // 1. Получаем базовые адреса (подставь свои из offsets.h)
        uintptr_t moduleBase = GetModuleBase(); // Твоя функция
        if (!moduleBase) {
            std::this_thread::sleep_for(std::chrono::milliseconds(100));
            continue;
        }

        uintptr_t localPlayer = read_mem<uintptr_t>(moduleBase + OFF_LOCAL_PLAYER);
        uintptr_t entityList = read_mem<uintptr_t>(moduleBase + OFF_ENTITY_LIST);

        float viewMatrix[16]{};
        memcpy(viewMatrix, reinterpret_cast<void*>(moduleBase + OFF_VIEW_MATRIX), sizeof(viewMatrix));

        // 2. ESP
        if (esp_players || esp_items) {
            // Получаем размер экрана (примерно, подставь свой)
            int screenW = 1920, screenH = 1080; 
            
            for (size_t i = 0; i < ENTITY_COUNT; ++i) {
                uintptr_t entity = read_mem<uintptr_t>(entityList + i * ENTITY_SIZE);
                if (!entity || entity == localPlayer) continue;

                int health = read_mem<int>(entity + OFF_HEALTH);
                if (health <= 0) continue;

                Vec3 position = read_mem<Vec3>(entity + OFF_POSITION);
                Vec3 head = position;
                head.z += 72.0f;

                Vec2 screen;
                if (!w2s(head, viewMatrix, screenW, screenH, screen)) continue;

                // Рисуем ESP, если включено
                if (esp_players) {
                    ImDrawList* draw = ImGui::GetBackgroundDrawList();
                    if (esp_box) {
                        draw->AddRect(ImVec2(screen.x - 30, screen.y - 60), ImVec2(screen.x + 30, screen.y + 60), IM_COL32(255, 0, 0, 255), 0.0f, 0, 2.0f);
                    }
                    if (esp_name) {
                        draw->AddText(ImVec2(screen.x - 20, screen.y - 80), IM_COL32(255, 255, 255, 255), "Enemy");
                    }
                    if (esp_health) {
                        draw->AddRectFilled(ImVec2(screen.x - 35, screen.y - 60), ImVec2(screen.x - 30, screen.y - 60 + (120 * health / 100)), IM_COL32(0, 255, 0, 255));
                    }
                    if (esp_distance) {
                        char buf[32];
                        sprintf(buf, "%.0fm", screen.z); // Условно
                        draw->AddText(ImVec2(screen.x - 15, screen.y + 70), IM_COL32(255, 255, 255, 255), buf);
                    }
                    if (esp_line) {
                        draw->AddLine(ImVec2(screenW / 2, 0), ImVec2(screen.x, screen.y), IM_COL32(255, 0, 0, 255), 1.0f);
                    }
                }
            }
        }

        // 3. Speed Crouch
        if (speed_crouch && localPlayer) {
            uintptr_t movement = read_mem<uintptr_t>(localPlayer + OFF_CHARACTER_MOVEMENT);
            if (movement) {
                write_mem<float>(movement + OFF_MAX_CROUCH_SPEED, speed_value);
            }
        }

        // 4. Long Arm
        if (long_arm && localPlayer) {
            write_mem<float>(localPlayer + OFF_INTERACT_DIST, long_arm_value);
        }

        std::this_thread::sleep_for(std::chrono::milliseconds(1));
    }
}

// --- Точка входа (JNI) ---
extern "C" JNIEXPORT void JNICALL
Java_com_tiffany_loader_Injector_nativeStart(JNIEnv* env, jclass clazz) {
    LOGI("Cheat started");
    
    // Инициализация ImGui (примерная, зависит от твоей реализации)
    // ImGui::CreateContext();
    // ImGui_ImplOpenGL3_Init("#version 300 es");
    
    std::thread cheatThread(CheatLoop);
    cheatThread.detach();
    
    // Основной цикл рендера (зависит от твоей интеграции с игрой)
    while (true) {
        // ImGui_ImplOpenGL3_NewFrame();
        // ImGui::NewFrame();
        RenderMenu();
        // ImGui::Render();
        // ImGui_ImplOpenGL3_RenderDrawData(ImGui::GetDrawData());
        
        std::this_thread::sleep_for(std::chrono::milliseconds(16)); // ~60 FPS
    }
}
