/**
Copyright (c) 2007-2013 Alysson Bessani, Eduardo Alchieri, Paulo Sousa, and the authors indicated in the @author tags

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
*/
package bftsmart.tom.server.optimizedstatetransfer;

import java.io.Externalizable;
import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectOutput;
import java.util.ArrayList;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered.Cluster;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered.ProofNode;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.selfvalidated.SVNode;
import bftsmart.tom.core.messages.TOMMessage;
import bftsmart.tom.server.defaultservices.CommandsInfo;
import bftsmart.tom.server.defaultservices.DefaultApplicationState;

/**
 * This class represents a state transfered from a replica to another. The clusters associated
 * with the last version of the skiplist, and the message batches received since the same version
 * comprises the sender's current state
 * 
 * @author Eliã Batista
 */
public class OSTApplicationState extends DefaultApplicationState implements Externalizable {

    private ArrayList<Cluster> clusters;
    private int version;
    private int skipListSize;
    private int numClusters;
    private Logger logger = LoggerFactory.getLogger(this.getClass());

    public OSTApplicationState(){
        // super();
        clusters = new ArrayList<>();
        version = -1;
        skipListSize = -1;
        numClusters = -1;
    }

    public OSTApplicationState(
        CommandsInfo[] messageBatches, 
        int lastCheckpointCID, 
        int lastCID, 
        int pid, 
        TreeMap<Integer, TOMMessage> lastReplies, 
        byte[] lastRepliesHash, 
        ArrayList<Cluster> clusters, 
        int version, 
        int skipListSize, int numClusters) 
    {
        super(messageBatches, lastCheckpointCID, lastCID, null, null, pid, lastReplies, lastRepliesHash);
        this.clusters = clusters;
        this.version = version;
        this.skipListSize = skipListSize;
        this.numClusters = numClusters;
    }

    public ArrayList<Cluster> getClusters() {
        if (clusters == null) {
            clusters = new ArrayList<Cluster>();
        }
        return clusters;
    }

    public int getVersion() {
        return version;
    }

    public int getSkipListSize() {
        return skipListSize;
    }

    public int getNumClusters() {
        return numClusters;
    }

    @Override
    public void writeExternal(ObjectOutput out) throws IOException {
        out.writeInt(getLastCheckpointCID());
        out.writeInt(getLastCID());
        out.writeInt(version);
        out.writeInt(skipListSize);
        out.writeInt(numClusters);
        out.writeObject(lastReplies);
        out.writeObject(lastRepliesHash);
        out.writeObject(getMessageBatches());

        if(clusters != null && !clusters.isEmpty()){
            
            out.writeInt(clusters.size());
            byte [] trustedRootHash = clusters.get(0).getTrustedRootHash();
            out.writeInt(trustedRootHash.length);
            out.write(trustedRootHash);

            for (Cluster cluster : clusters) {
                out.writeInt(cluster.getIndex()); // serialize the index of the cluster
                // out.writeInt(cluster.getMaxVersions());
                out.writeInt(cluster.getNumNodesBaseLevel()); // serialize the number of nodes in the base level
        
                // write nodes
                SVNode current = cluster.getFirst();
    
                while(current != null && current.getKey() < cluster.getKeyDelimRight()){
                    out.writeInt(current.getKey());
                    out.writeShort(current.getHeight(version));
                    out.writeBoolean(current.isDeleted());
                    
                    if(current.getValue() != null && current.getValue().length > 0){
                        out.writeInt(current.getValue().length);
                        out.write(current.getValue());
                    }
                    else{
                        out.writeInt(0);
                    }
                    current = current.getRight(version);
                }
    
                // write proof
                out.writeInt(cluster.getProof().size());
                for(ArrayList<ProofNode> level : cluster.getProof()){
                    out.writeInt(level.size());
                    for(ProofNode node : level){
                        out.writeInt(node.getKey());
                        out.writeInt(node.getLevel());
                        if(node.getHash() != null){
                            out.writeInt(node.getHash().length);
                            out.write(node.getHash());
                        }
                        else {
                            out.writeInt(0);
                        }
                    }
                }
            }
        }
        else {
            out.writeInt(0);
        }

    }

    @Override
    public void readExternal(ObjectInput in) throws IOException, ClassNotFoundException {
        lastCheckpointCID = in.readInt();
        lastCID = in.readInt();
        version = in.readInt();
        skipListSize = in.readInt();
        numClusters = in.readInt();
        lastReplies = (TreeMap<Integer, TOMMessage>) in.readObject();
        lastRepliesHash = (byte[]) in.readObject();
        setMessageBatches((CommandsInfo[]) in.readObject());

        int numClusters = in.readInt();

        if(numClusters > 0){
            int lengthHash = in.readInt();
            byte [] trustedRootHash = new byte[lengthHash];
            in.readFully(trustedRootHash);

            for (int i = 0; i < numClusters; i++) {
                Cluster cluster = new Cluster(in.readInt());
                // cluster.setMaxVersions(in.readInt());
                cluster.setNumNodesBaseLevel(in.readInt());
                cluster.setTrustedRootHash(trustedRootHash);

                SVNode current = null;
                for (int j = 0; j < cluster.getNumNodesBaseLevel(); j++) {
                    int key = in.readInt();
                    short height = in.readShort();
                    cluster.setHeight(height);
                    boolean deleted = in.readBoolean();
                    byte [] value = null;
                    int valueLength = in.readInt();
                    if(valueLength > 0){
                        value = new byte[valueLength];
                        in.readFully(value);
                    }
                    SVNode node = new SVNode(key, value,0, this.version,  height);//cluster.getMaxVersions(),
                    if(deleted){
                        node.logicalDelete();
                    }
                    if (j == 0) {
                        cluster.setFirst(node);
                    }
                    if(current != null){
                        current.setRight(node, version);
                        node.setLeft(current, version);
                    }
                    current = node;
                }

                // read proof
                int proofSize = in.readInt();
                for(int k = 0; k < proofSize; k++){
                    int proofNodesSize = in.readInt();
                    ArrayList<ProofNode> proofNodes = new ArrayList<>();
                    for(int j = 0; j < proofNodesSize; j++){
                        int key = in.readInt();
                        ProofNode proofNode = new ProofNode(key);
                        int level = in.readInt();
                        proofNode.setLevel(level);
                        int hashSize = in.readInt();
                        if(hashSize > 0){
                            byte[] hash = new byte[hashSize];
                            in.readFully(hash);
                            proofNode.setHash(hash);
                        } 
                        proofNodes.add(proofNode);
                    }
                    cluster.getProof().add(proofNodes);
                }
                clusters.add(cluster);
            }

        }
    }

    public byte[] getLastRepliesHash() {
        return lastRepliesHash;
    }

}
