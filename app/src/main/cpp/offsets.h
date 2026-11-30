#pragma once
#include <stdint.h>

namespace OFF {
    constexpr uint64_t GWorld           = 0x0F2A100;
    constexpr uint64_t PersistentLevel  = 0x30;
    constexpr uint64_t Actors           = 0x2E0;
    constexpr uint64_t LocalPlayers     = 0x38;
    constexpr uint64_t PlayerController = 0x30;
    constexpr uint64_t AcknowledgedPawn = 0x2C8;
    constexpr uint64_t PlayerCamera     = 0x3A8;
    constexpr uint64_t CameraCache      = 0x1A0;
    constexpr uint64_t ViewMatrix       = 0x20;   // добавлено: матрица вида в CameraCache
    constexpr uint64_t RootComponent    = 0x1B0;
    constexpr uint64_t RelativeLocation = 0x150;
    constexpr uint64_t CharacterMovement= 0x2C0;
    constexpr uint64_t bIsCrouched      = 0x2B8;
    constexpr uint64_t MaxCrouchSpeed   = 0x238;
    constexpr uint64_t InteractDist     = 0x7A8;  // добавлено: дистанция взаимодействия (Long Arm)
}
