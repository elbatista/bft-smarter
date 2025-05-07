
pkill -f 'java.*optimizedstatetransfer*'

./gradlew installDist

basedir=~/projects/bft-smarter

cd build/install/library

./smartrun.sh bftsmart.demo.map.optimizedstatetransfer.MapServer 0 > $basedir/logs/replica0.txt & sleep 1
./smartrun.sh bftsmart.demo.map.optimizedstatetransfer.MapServer 1 > $basedir/logs/replica1.txt & sleep 1
./smartrun.sh bftsmart.demo.map.optimizedstatetransfer.MapServer 2 > $basedir/logs/replica2.txt & sleep 1
./smartrun.sh bftsmart.demo.map.optimizedstatetransfer.MapServer 3 > $basedir/logs/replica3.txt & sleep 1

sleep 5

./smartrun.sh bftsmart.demo.map.optimizedstatetransfer.MapClient 1001 20000 > $basedir/logs/client1001.txt & sleep 1

sleep 10

pkill -f 'java.*MapServer 1'

sleep 3

./smartrun.sh bftsmart.demo.map.optimizedstatetransfer.MapServer 1 >> $basedir/logs/replica1.txt & sleep 1

# sleep 10 

# pkill -f 'java.*optimizedstatetransfer*'
