#!/bin/bash


replicas=$1
numClients=$2
clevel=$3
basedir=~/bft-smarter

cd $basedir;
echo compiling source code;
./gradlew installDist;

cd $basedir/build/install/library;
./smartrun.sh bftsmart.demo.map.optimizedstatetransfer.PlotResults $replicas $numClients $clevel