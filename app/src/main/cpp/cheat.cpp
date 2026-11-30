#include <jni.h>
#include <android/log.h>
#include <unistd.h>
#include <sys/mman.h>
#include <cstring>
#include <cstdio>
#include <cmath>
#include <thread>
#include <atomic>
#include <vector>
#include <string>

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

struct Vec3 { float x, y, z; };
struct Vec2 { float x, y; };

// --- Чтение памяти (внутри процесса игры) ---
template <typename T>
T read_mem(uintptr_t addr) {
    if (!addr) return T{};
    return *reinterpret_cast<T*>(addr);
}

template <typename T>
void write_mem(uintptr_t addr, T val) {
    if (!addr) return;
    *reinterpret_cast<T*>(addr) = val;
}

// Получение базы libUE4.so
uintptr_t GetModuleBase() {
    FILE* f = fopen("/proc/self/maps", "r");
    if (!f) return 0;
    char line[512];
    uintptr_t base = 0;
    while (fgets(line, sizeof(line), f)) {
        if (strstr(line, "libUE4.so")) {
            sscanf(line, "%lx", &base);
            break;
        }
    }
    fclose(f);
    return base;
}

// WorldToScreen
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
    if (showMenu) {
        ApplyJarvisStyle();
        ImGui::SetNextWindowSize(ImVec2(500, 350), ImGuiCond_FirstUseEver);
        ImGui::Begin("JARVIS | 4.6.0", &showMenu, ImGuiWindowFlags_NoCollapse);
        
        if (ImGui::BeginTabBar("Tabs")) {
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

    // Плавающий кружок
    ImGui::SetNextWindowPos(ImVec2(100, 100), ImGuiCond_Once);
    ImGui::SetNextWindowSize(ImVec2(60, 60));
    ImGui::Begin("JarvisCircle", nullptr, ImGuiWindowFlags_NoTitleBar | ImGuiWindowFlags_NoResize | ImGuiWindowFlags_NoScrollbar | ImGuiWindowFlags_NoCollapse | ImGuiWindowFlags_NoBackground);
    
    ImVec2 windowPos = ImGui::GetWindowPos();
    ImVec2 center = ImVec2(windowPos.x + 30, windowPos.y + 30);
    
    ImGui::GetWindowDrawList()->AddCircleFilled(center, 30, IM_COL32(0, 255, 0, 255));
    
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

// --- Логика чита ---
void CheatLoop() {
    while (true) {
        uintptr_t base = GetModuleBase();
        if (!base) {
            std::this_thread::sleep_for(std::chrono::milliseconds(100));
            continue;
        }

        // 1. Получаем GWorld
        uintptr_t gworld = read_mem<uintptr_t>(base + OFF::GWorld);
        if (!gworld) continue;

        // 2. Получаем PersistentLevel
        uintptr_t persistentLevel = read_mem<uintptr_t>(gworld + OFF::PersistentLevel);
        if (!persistentLevel) continue;

        // 3. Получаем Actors (TArray<AActor*>)
        uintptr_t actorsData = read_mem<uintptr_t>(persistentLevel + OFF::Actors);
        // TODO: Добавь Count в offsets.h, обычно это +0x8 от Actors
        int actorsCount = read_mem<int>(persistentLevel + OFF::Actors + 0x8);
        if (!actorsData || actorsCount <= 0 || actorsCount > 10000) continue;

        // 4. Получаем LocalPlayer
        uintptr_t localPlayers = read_mem<uintptr_t>(gworld + OFF::LocalPlayers);
        if (!localPlayers) continue;
        uintptr_t localPlayer = read_mem<uintptr_t>(localPlayers);
        if (!localPlayer) continue;

        // 5. Получаем PlayerController
        uintptr_t playerController = read_mem<uintptr_t>(localPlayer + OFF::PlayerController);
        if (!playerController) continue;

        // 6. Получаем AcknowledgedPawn (локальная пешка)
        uintptr_t localPawn = read_mem<uintptr_t>(playerController + OFF::AcknowledgedPawn);
        if (!localPawn) continue;

        // 7. Получаем позицию локального игрока
        uintptr_t localRoot = read_mem<uintptr_t>(localPawn + OFF::RootComponent);
        if (!localRoot) continue;
        Vec3 localPos = read_mem<Vec3>(localRoot + OFF::RelativeLocation);

        // 8. Получаем ViewMatrix (TODO: нет в offsets.h)
        // uintptr_t playerCamera = read_mem<uintptr_t>(playerController + OFF::PlayerCamera);
        // float viewMatrix[16];
        // memcpy(viewMatrix, reinterpret_cast<void*>(playerCamera + OFF::CameraCache + 0x20), sizeof(viewMatrix));
        float viewMatrix[16] = {0}; // Заглушка

        // --- ESP ---
        if (esp_players || esp_items) {
            int screenW = 1920, screenH = 1080; // Замени на реальный размер экрана
            ImDrawList* draw = ImGui::GetBackgroundDrawList();

            for (int i = 0; i < actorsCount; i++) {
                uintptr_t actor = read_mem<uintptr_t>(actorsData + i * 8);
                if (!actor || actor == localPawn) continue;

                uintptr_t root = read_mem<uintptr_t>(actor + OFF::RootComponent);
                if (!root) continue;
                Vec3 pos = read_mem<Vec3>(root + OFF::RelativeLocation);

                float dist = sqrt(pow(pos.x - localPos.x, 2) + pow(pos.y - localPos.y, 2) + pow(pos.z - localPos.z, 2));
                if (dist > esp_item_radius) continue;

                Vec2 screen;
                // Если viewMatrix не нулевая, используем w2s
                // if (!w2s(pos, viewMatrix, screenW, screenH, screen)) continue;

                // Заглушка для отрисовки (без w2s, просто в центре экрана)
                screen.x = screenW / 2;
                screen.y = screenH / 2;

                if (esp_players) {
                    if (esp_box) {
                        draw->AddRect(ImVec2(screen.x - 30, screen.y - 60), ImVec2(screen.x + 30, screen.y + 60), IM_COL32(255, 0, 0, 255), 0.0f, 0, 2.0f);
                    }
                    if (esp_name) {
                        draw->AddText(ImVec2(screen.x - 20, screen.y - 80), IM_COL32(255, 255, 255, 255), "Enemy");
                    }
                    if (esp_distance) {
                        char buf[32];
                        sprintf(buf, "%.0fm", dist);
                        draw->AddText(ImVec2(screen.x - 15, screen.y + 70), IM_COL32(255, 255, 255, 255), buf);
                    }
                    if (esp_line) {
                        draw->AddLine(ImVec2(screenW / 2, 0), ImVec2(screen.x, screen.y), IM_COL32(255, 0, 0, 255), 1.0f);
                    }
                }
            }
        }

        // --- Speed Crouch ---
        if (speed_crouch && localPawn) {
            uintptr_t movement = read_mem<uintptr_t>(localPawn + OFF::CharacterMovement);
            if (movement) {
                write_mem<float>(movement + OFF::MaxCrouchSpeed, speed_value);
            }
        }

        // --- Long Arm ---
        // В offsets.h нет смещения для interactDist. 
        // Если знаешь его, добавь в offsets.h и раскомментируй:
        // if (long_arm && localPawn) {
        //     write_mem<float>(localPawn + 0x7A8, long_arm_value);
        // }

        std::this_thread::sleep_for(std::chrono::milliseconds(1));
    }
}

// --- Точка входа (JNI) ---
extern "C" JNIEXPORT void JNICALL
Java_com_tiffany_loader_Injector_nativeStart(JNIEnv* env, jclass clazz) {
    LOGI("Cheat started");
    
    // Инициализация ImGui (зависит от твоей реализации)
    // ImGui::CreateContext();
    // ImGui_ImplOpenGL3_Init("#version 300 es");
    
    std::thread cheatThread(CheatLoop);
    cheatThread.detach();
    
    while (true) {
        // ImGui_ImplOpenGL3_NewFrame();
        // ImGui::NewFrame();
        RenderMenu();
        // ImGui::Render();
        // ImGui_ImplOpenGL3_RenderDrawData(ImGui::GetDrawData());
        
        std::this_thread::sleep_for(std::chrono::milliseconds(16));
    }
}
