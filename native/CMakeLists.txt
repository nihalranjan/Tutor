cmake_minimum_required(VERSION 3.22)
project(tutor_llama CXX C)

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

add_library(tutor_llama SHARED src/tutor_llama.cpp)

if(NOT ANDROID)
    find_package(JNI REQUIRED)
    target_include_directories(tutor_llama PRIVATE ${JNI_INCLUDE_DIRS})
endif()

target_link_libraries(tutor_llama PRIVATE llama ggml)
if(ANDROID)
    target_link_libraries(tutor_llama PRIVATE log android)
endif()
