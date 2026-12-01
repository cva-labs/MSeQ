cmake_minimum_required(VERSION 3.22.1)
project(qy70engine LANGUAGES CXX)

find_package(oboe REQUIRED CONFIG)

add_library(qy70engine SHARED engine.cpp jni_bridge.cpp)
target_compile_features(qy70engine PRIVATE cxx_std_17)
target_link_libraries(qy70engine oboe::oboe log android)
