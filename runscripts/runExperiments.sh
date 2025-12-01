#!/bin/bash

experiments=(1)
clevels=(9) #3 4 5 6 7 8 9 10)
valsizes=(1024)
clients=( 1200 )
# 10250 - 10mb
# 102400 - 100mb
# 512000 - 500mb
# 1050000 - 1gb
# 1570000 - 1.5gb
# 2097152 - 2GB
# 3145728 - 3gb
# 4194304 - 4gb
# 5240000 - 5gb
sizes=(4194304)
replicas=(4) #1 2 3 4 5)
f=1
basedir=~/bft-smarter;
firstNode=50
byzRep=-1
checkpointPeriod=3000

for r in "${replicas[@]}"
do

    # ----
    # Output file name
    output_file="$basedir/config/hosts.config"

    # Starting IP and ports
    base_ip="192.168.3"
    start_ip_suffix=$firstNode
    start_port=11000

    # Number of nodes
    num_nodes=$r

    # Clear or create the file
    > "$output_file"

    # Generate the lines
    for ((i=0; i<num_nodes; i++)); do
    ip_suffix=$((start_ip_suffix + i))
    ip="$base_ip.$ip_suffix"
    port1=$((start_port + i * 10))
    port2=$((port1 + 1))
    echo "$i $ip $port1 $port2" >> "$output_file"
    done

    configfile="$basedir/config/system.config"
    # calcula 3f + 1
    n=$((3 * f + 1))
    # gera lista de réplicas 0,1,2,...,n-1
    replicas=$(seq -s, 0 $((n - 1)))
    # usa sed para substituir as linhas
    sed -i -E \
    -e "s/^system\.servers\.num *= *.*/system.servers.num = $n/" \
    -e "s/^system\.servers\.f *= *.*/system.servers.f = $f/" \
    -e "s/^system\.initial\.view *= *.*/system.initial.view = $replicas/" \
    -e "s/^system\.ost\.replica\.emulatesByzBehavior *= *.*/system.ost.replica.emulatesByzBehavior = $byzRep/" \
    -e "s/^system\.totalordermulticast\.checkpoint_period *= *.*/system.totalordermulticast.checkpoint_period = $checkpointPeriod/" \
    "$configfile"

    # ---
    cd $basedir;
    echo compiling source code
    ./gradlew installDist

    # sleep 1;
    for clevel in "${clevels[@]}"
    do
        for size in "${sizes[@]}"
        do
            for valsize in "${valsizes[@]}"
            do
                for exp in "${experiments[@]}"
                do
                    for cli in "${clients[@]}"
                    do
                        ./runscripts/killAll.sh $firstNode 80
                        ./runscripts/runDSLabCluster.sh $clevel $valsize $r $exp $size $firstNode $cli $byzRep $checkpointPeriod $1;
                    done
                done
            done
        done
    done
done