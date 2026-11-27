cmake_minimum_required(VERSION 3.22.1)
project(cellularmonitor LANGUAGES C)

set(CMAKE_C_STANDARD 17)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_C_EXTENSIONS OFF)
add_compile_options(-Wall -Wextra -Werror -O2)
add_link_options(-Wl,-z,max-page-size=16384)

add_executable(nrreader reader_main.c reader.c protocol.c dci.c)
target_link_libraries(nrreader PRIVATE dl)
# Package the standalone helper alongside JNI libraries for nativeLibraryDir extraction.
set_target_properties(nrreader PROPERTIES OUTPUT_NAME libnrreader.so
    RUNTIME_OUTPUT_DIRECTORY "${CMAKE_LIBRARY_OUTPUT_DIRECTORY}")

add_library(readerpipe SHARED reader_pipe.c)
