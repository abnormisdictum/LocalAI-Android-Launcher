cmake_minimum_required(VERSION 3.31)
project(thinker C CXX)
set(CMAKE_CXX_STANDARD 17)

# Only the engine itself: no tools, no server, no web access. OpenMP would add a library of its own.
set(BUILD_SHARED_LIBS OFF)
set(LLAMA_BUILD_COMMON ON)
set(LLAMA_OPENSSL OFF)
set(LLAMA_SUBPROCESS OFF)
set(GGML_NATIVE OFF)
set(GGML_OPENMP OFF)
set(GGML_LLAMAFILE OFF)
if(ANDROID)
    # Phones since about 2018. Thinker.kt checks for it before it loads this.
    set(GGML_CPU_ARM_ARCH "armv8.2-a+dotprod+fp16")
endif()
add_subdirectory(${LLAMA_DIR} llama EXCLUDE_FROM_ALL)

add_library(thinker SHARED thinker.cpp jni.cpp)
target_link_libraries(thinker PRIVATE llama llama-common)
target_link_options(thinker PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL)
if(ANDROID)
    target_link_options(thinker PRIVATE -s -Wl,-z,max-page-size=16384)
endif()
