#!/bin/bash

experiments=(1)
clevels=(5) #3 4 5 6 7 8 9 10)
valsizes=(1024)

# 10250 - 10mb
# 102400 - 100mb
# 512000 - 500mb
# 1050000 - 1gb
# 1570000 - 1.5gb
sizes=(1570000)
replicas=(7) #1 2 3 4 5)
basedir=~/bft-smarter;

# cd $basedir;
# echo compiling source code
# ./gradlew installDist

# sleep 1;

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
                    ./runscripts/killAll.sh 62 80
                    ./runscripts/runDSLabCluster.sh $clevel $valsize $r $exp $size $1;
                done
            done
        done
    done
done