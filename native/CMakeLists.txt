cmake_minimum_required(VERSION 3.22)
project(tutor_llama CXX C)

# One JNI library holds both the tutor LLM (llama.cpp) and offline speech recognition
# (whisper.cpp). whisper is compiled against llama.cpp's ggml so there is a single copy of ggml.

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# Build llama.cpp as static libraries inside our one shared JNI library.
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_APP OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_UI OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
# Never tune for the build machine: the library ships to students' PCs and phones.
# TUTOR_NATIVE=ON gives a faster build for this machine only (local experiments).
option(TUTOR_NATIVE "Optimise for the CPU of the build machine" OFF)
if(TUTOR_NATIVE AND NOT ANDROID)
    set(GGML_NATIVE ON CACHE BOOL "" FORCE)
else()
    set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
    if(NOT ANDROID AND CMAKE_SYSTEM_PROCESSOR MATCHES "^(x86_64|AMD64|amd64|x64)$")
        # Baseline for desktops: AVX2 + FMA + F16C (Intel Haswell 2013+, AMD Zen / Excavator+).
        # AVX-512 stays off so the library runs on common laptop CPUs.
        set(GGML_AVX ON CACHE BOOL "" FORCE)
        set(GGML_AVX2 ON CACHE BOOL "" FORCE)
        set(GGML_FMA ON CACHE BOOL "" FORCE)
        set(GGML_F16C ON CACHE BOOL "" FORCE)
        set(GGML_BMI2 ON CACHE BOOL "" FORCE)
        set(GGML_AVX512 OFF CACHE BOOL "" FORCE)
        set(GGML_AVX512_VBMI OFF CACHE BOOL "" FORCE)
        set(GGML_AVX512_VNNI OFF CACHE BOOL "" FORCE)
        set(GGML_AVX512_BF16 OFF CACHE BOOL "" FORCE)
        set(GGML_AVX_VNNI OFF CACHE BOOL "" FORCE)
        set(GGML_AMX_TILE OFF CACHE BOOL "" FORCE)
        set(GGML_AMX_INT8 OFF CACHE BOOL "" FORCE)
        set(GGML_AMX_BF16 OFF CACHE BOOL "" FORCE)
    endif()
endif()

add_subdirectory(llama.cpp EXCLUDE_FROM_ALL)

add_library(tutor_whisper_core STATIC
    whisper.cpp/src/whisper.cpp
    whisper.cpp/src/aneforge/whisper-aneforge.cpp)
target_include_directories(tutor_whisper_core PUBLIC whisper.cpp/include whisper.cpp/src)
target_link_libraries(tutor_whisper_core PUBLIC ggml)
target_compile_definitions(tutor_whisper_core PRIVATE WHISPER_VERSION="tutor-bundled")
if(MSVC)
    target_compile_definitions(tutor_whisper_core PRIVATE _CRT_SECURE_NO_WARNINGS)
endif()

add_library(tutor_llama SHARED src/tutor_llama.cpp src/tutor_whisper.cpp)

if(NOT ANDROID)
    find_package(JNI REQUIRED)
    target_include_directories(tutor_llama PRIVATE ${JNI_INCLUDE_DIRS})
endif()

target_link_libraries(tutor_llama PRIVATE llama tutor_whisper_core ggml)
if(ANDROID)
    target_link_libraries(tutor_llama PRIVATE log android)
endif()
