#include "../../native/engine.cpp"
#include <fcntl.h>
#include <iostream>
int main(int argc, char **argv) {
    if(argc!=2)return 1;
    int fd=open(argv[1],O_RDONLY);
    if(fd<0)return 2;
    Request r;
    const int status=r.run(fd,-1,"What is the capital of France? Answer with one word.",32,2048,3,0);
    close(fd);
    std::cout<<"status="<<status<<" tokens="<<r.count<<" peakKiB="<<r.guard.peak<<" output="<<r.answer.substr(0,160)<<std::endl;
    if((status!=0 && status!=10)||r.count==0||r.answer.empty())return 3;
    std::cout<<"PASS actual Qwen GGUF inference without adapter on CPU host"<<std::endl;
}
