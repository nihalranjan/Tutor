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
if(ANDROID)
    # Portable ARM build; GPU (Vulkan/OpenCL) is enabled per device class in a later phase.
    set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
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
