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
package bftsmart.statemanagement.optimizedstatetransfer;

import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectOutput;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import bftsmart.reconfiguration.views.View;
import bftsmart.statemanagement.ApplicationState;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered.Cluster;
// import bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered.ProofNode;
// import bftsmart.statemanagement.optimizedstatetransfer.skiplist.selfvalidated.SVNode;
import bftsmart.statemanagement.standard.StandardSMMessage;

/**
 * 
 * @author Eliã Batista
 *
 */
public class OSTSMMessage extends StandardSMMessage {

	// private ArrayList<Cluster> clusters;
    private List<Integer> invalidClusters;
    private int version = -1; // version of the skiplist
    // private int size = -1; // size of the skiplist

    private InetSocketAddress address;

    public OSTSMMessage(int sender, int cid, int type, ApplicationState state, View view, int regency, int leader, 
    //ArrayList<Cluster> clusters, 
    int version, //int size
    InetSocketAddress address
    ) {
    	super(sender, cid, type, -1, state, view, regency, leader);
    	// this.clusters = clusters;
    	this.version = version;
        // this.size = size;
        this.address = address;
    }

    public OSTSMMessage(int sender, int cid, int type, ApplicationState state, View view, int regency, int leader, 
        ArrayList<Cluster> clusters, 
        int version, 
        int size, 
        InetSocketAddress add,
        List<Integer> invalidClusters
    ) {
    	this(sender, cid, type, state, view, regency, leader, 
        // clusters, 
        version, 
        // size
        add
        );
        this.invalidClusters = invalidClusters;
    }
	
    public OSTSMMessage() {
    	super();
        // clusters = new ArrayList<Cluster>();
    }
    
    // public ArrayList<Cluster> getClusters() {
    //     return clusters;
    // }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    // public void setSize(int size) {
    //     this.size = size;
    // }

    public List<Integer> getInvalidClusters() {
        return invalidClusters;
    }

    @Override
    public void writeExternal(ObjectOutput out) throws IOException{
        super.writeExternal(out);
        out.writeInt(version);
        // out.writeInt(size);
        out.writeObject(address);

        // Write invalid clusters, if any
        if(invalidClusters != null && !invalidClusters.isEmpty()){
            out.writeInt(invalidClusters.size());
            for(Integer invalidCluster : invalidClusters){
                out.writeInt(invalidCluster);
            }
        }
        else {
            out.writeInt(0);
        }

        // // Write clusters, if any
        // if(clusters == null || clusters.isEmpty()){
        //     out.writeBoolean(false);
        //     return;
        // }
        // out.writeBoolean(true);

        // byte [] trustedRootHash = clusters.get(0).getTrustedRootHash();
        // if(trustedRootHash != null){
        //     out.writeInt(trustedRootHash.length);
        //     out.write(trustedRootHash);
        // }
        // else {
        //     out.writeInt(0);
        // }

        // out.writeInt(clusters.size());
        // for (Cluster cluster : clusters) {
        //     out.writeInt(cluster.getIndex()); // serialize the index of the cluster
        //     out.writeInt(cluster.getMaxVersions());
        //     out.writeInt(cluster.getNumNodesBaseLevel()); // serialize the number of nodes in the base level
    
        //     // write nodes
        //     SVNode current = cluster.getFirst();

        //     while(current != null && current.getKey() < cluster.getKeyDelimRight()){
        //         out.writeInt(current.getKey());
        //         out.writeShort(current.getHeight(version));
        //         out.writeBoolean(current.isDeleted());
                
        //         if(current.getValue() != null && current.getValue().length > 0){
        //             out.writeInt(current.getValue().length);
        //             out.write(current.getValue());
        //         }
        //         else{
        //             out.writeInt(0);
        //         }

        //         current = current.getRight(version);
        //     }

        //     // write proof
        //     out.writeInt(cluster.getProof().size());
        //     for(ArrayList<ProofNode> level : cluster.getProof()){
        //         out.writeInt(level.size());
        //         for(ProofNode node : level){
        //             out.writeInt(node.getKey());
        //             out.writeInt(node.getLevel());
        //             if(node.getHash() != null){
        //                 out.writeInt(node.getHash().length);
        //                 out.write(node.getHash());
        //             }
        //             else {
        //                 out.writeInt(0);
        //             }
        //         }
        //     }
        // }
    
    
    }

    @Override
    public void readExternal(ObjectInput in) throws IOException, ClassNotFoundException{
        super.readExternal(in);
        setVersion(in.readInt());
        // setSize(in.readInt());
        address = (InetSocketAddress) in.readObject();

        // Read invalid clusters
        int invalidClustersSize = in.readInt();
        if(invalidClustersSize > 0){
            invalidClusters = new ArrayList<>();
            for(int i = 0; i < invalidClustersSize; i++){
                invalidClusters.add(in.readInt());
            }
        }

        // // Read clusters
        // if(in.readBoolean()){
        //     int lengthHash = in.readInt();
        //     byte [] trustedRootHash = new byte[lengthHash];
        //     in.readFully(trustedRootHash);
        //     int numClusters = in.readInt();
        //     // clusters = new ArrayList<Cluster>();
        //     for (int i = 0; i < numClusters; i++) {
        //         Cluster cluster = new Cluster(in.readInt());
        //         cluster.setMaxVersions(in.readInt());
        //         cluster.setNumNodesBaseLevel(in.readInt());
        //         cluster.setTrustedRootHash(trustedRootHash);

        //         SVNode current = null;
        //         for (int j = 0; j < cluster.getNumNodesBaseLevel(); j++) {
        //             int key = in.readInt();
        //             short height = in.readShort();
        //             cluster.setHeight(height);
        //             boolean deleted = in.readBoolean();
        //             byte [] value = null;
        //             int valueLength = in.readInt();
        //             if(valueLength > 0){
        //                 value = new byte[valueLength];
        //                 in.readFully(value);
        //             }
        //             SVNode node = new SVNode(key, value,0, this.version, cluster.getMaxVersions(), height);
        //             if(deleted){
        //                 node.logicalDelete();
        //             }
        //             if (j == 0) {
        //                 cluster.setFirst(node);
        //             }
        //             if(current != null){
        //                 current.setRight(node, version);
        //                 node.setLeft(current, version);
        //             }
        //             current = node;
        //         }

        //         // read proof
        //         int proofSize = in.readInt();
        //         for(int k = 0; k < proofSize; k++){
        //             int proofNodesSize = in.readInt();
        //             ArrayList<ProofNode> proofNodes = new ArrayList<>();
        //             for(int j = 0; j < proofNodesSize; j++){
        //                 int key = in.readInt();
        //                 ProofNode proofNode = new ProofNode(key);
        //                 int level = in.readInt();
        //                 proofNode.setLevel(level);
        //                 int hashSize = in.readInt();
        //                 if(hashSize > 0){
        //                     byte[] hash = new byte[hashSize];
        //                     in.readFully(hash);
        //                     proofNode.setHash(hash);
        //                 } 
        //                 proofNodes.add(proofNode);
        //             }
        //             cluster.getProof().add(proofNodes);
        //         }
        //         clusters.add(cluster);
        //     }
        // }
    
    }

    public InetSocketAddress getAddress() {
        return address;
    }

    // public int getSkipListSize() {
    //     return size;
    // }
}
