#!/bin/bash

experiments=(1)
clevels=(9) #3 4 5 6 7 8 9 10)
valsizes=(1024)
sizes=(1500000)
replicas=(4) #1 2 3 4 5)
basedir=~/bft-smarter;

cd $basedir;
echo compiling source code
./gradlew installDist

sleep 1;

for exp in "${experiments[@]}"
do
    for clevel in "${clevels[@]}"
    do
        for size in "${sizes[@]}"
        do
            for valsize in "${valsizes[@]}"
            do
                for r in "${replicas[@]}"
                do
                    ./runscripts/runDSLabCluster.sh $clevel $valsize $r $exp $size;
                done
            done
        done
    done
done