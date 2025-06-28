package bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.basic.Node;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.selfvalidated.SVNode;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.selfvalidated.SVSkipList;

public class Cluster {
    private int index;
    private byte [] trustedRootHash;
    private int numNodesBaseLevel;
    private int keyDelimRight, clusterLevel;
    private SVNode first, delimiter;
    private int /*maxVersions,*/ height;
    private ProofNode proofRoot;
    private ArrayList<ArrayList<ProofNode>> proof;
    private SVNode[] auxPointers, auxPointersLeft;
    private MessageDigest md;
    private Logger logger = LoggerFactory.getLogger(this.getClass());

    public ArrayList<ArrayList<ProofNode>> getProof() {
        return proof;
    }
    public SVNode getDelimiter() {
        return delimiter;
    }

    public void setDelimiter(SVNode delimiter) {
        this.delimiter = delimiter;
    }
    public SVNode[] getAuxPointers() {
        return auxPointers;
    }

    public byte[] getTrustedRootHash() {
        return trustedRootHash;
    }

    public void setTrustedRootHash(byte[] trustedRootHash) {
        this.trustedRootHash = trustedRootHash;
    }

    public ProofNode getProofRoot() {
        return proofRoot;
    }

    // public int getMaxVersions() {
    //     return maxVersions;
    // }

    // public void setMaxVersions(int maxVersions) {
    //     this.maxVersions = maxVersions;
    // }

    public Cluster(int index) {
        this.index = index;
        this.height = 0;
        proof = new ArrayList<>();
        try {
            this.md = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            e.printStackTrace();
        }
    }

    public int getIndex() {
        return index;
    }

    public int getNumNodesBaseLevel() {
        return numNodesBaseLevel;
    }

    public int getKeyDelimRight() {
        return keyDelimRight;
    }

    public SVNode getFirst() {
        return first;
    }

    public void setNumNodesBaseLevel(int numNodesBaseLevel) {
        this.numNodesBaseLevel = numNodesBaseLevel;
    }

    public void setKeyDelimRight(int keyDelimRight) {
        this.keyDelimRight = keyDelimRight;
    }

    public void setFirst(SVNode first) {
        this.first = first;
    }

    public void generateProof(SVNode clusterDelim, SVNode skiplistHead, int version) {
        SVNode current = clusterDelim;
        SVNode parent, uncle;
        Set<SVNode> parents = new HashSet<>();

        while(current != null) {
            ArrayList<ProofNode> proofNodes = new ArrayList<>();
            parent = findParent(current, version);
            if (parent == null) {
                ProofNode bnode = new ProofNode(current.getKey());
                bnode.setLevel(current.getLevel());
                proofNodes.add(bnode);
                proof.add(0, proofNodes);
                break;
            }
            parents.add(parent);
            uncle = parent.getRight(version);

            // from current go to the first child of the parent, then list to the rightmost child of the parent
            SVNode brother = parent.getDown(version);

            while(brother.getKey() < uncle.getKey()) {
                ProofNode bnode = new ProofNode(brother.getKey());
                bnode.setLevel(brother.getLevel());
                if(brother != null && !brother.isPosInf() && brother.getKey() != clusterDelim.getKey() && !parents.contains(brother)) {
                    bnode.setHash(brother.getHash());
                }
                proofNodes.add(bnode);
                brother = brother.getRight(version);
            }
            current = parent;
            proof.add(0, proofNodes);
        }
    }

    private SVNode findParent(SVNode node, int version) {
        while(node != null && node.getUp(version) == null) {
            node = node.getLeft(version);
        }
        if (node == null) {
            return null;
        }
        return node.getUp(version);
    }

    public void setProofRoot(ProofNode node) {
        this.proofRoot = node;
    }

    public void setHeight(int height) {
        if(height > this.height)
            this.height = height;
    }

    public int getHeight() {
        return height;
    }

    public void assembleProof() {
        for(int i = 0; i < getProof().size(); i++){
            ArrayList<ProofNode> level = getProof().get(i);
            
            if(getProofRoot() == null) setProofRoot(level.get(0));

            // connect proof nodes in the level (right)
            for(int j = 0; j < level.size(); j++){
                if((j+1) < level.size()){
                    level.get(j).setRight(level.get(j+1));
                }
            }
            // connect level to the next level (down)
            if((i+1) < getProof().size()){
                ArrayList<ProofNode> nextlevel = getProof().get(i+1);
                for(ProofNode a : level){
                    boolean breakk = false;
                    for(ProofNode b : nextlevel){
                        if(a.getKey() == b.getKey()){
                            a.setDown(b);
                            breakk = true;
                            break;
                        }
                    }
                    if(breakk) break;
                }
            }
        }
    }

    public void printProofQueue(){
        System.out.println("Proof Queue:");
        for(ArrayList<ProofNode> a : getProof()){
            for(ProofNode b : a){
                System.out.print(b + " ");
            }
            System.out.println();
        }
        System.out.println("---------");
    }

    public void assembleNodes(int version) {

        auxPointers = new SVNode[height];
        SVNode current = getFirst();
        while(current != null ){
            SVNode aux = current;
            for(int i = 0; i < current.getHeight(version); i++) {
                SVNode up = new SVNode(current.getKey(), null, i+1, version);//, getMaxVersions()
                if(aux.isDeleted()) {
                    up.logicalDelete();
                }
                up.setDown(aux, version);
                aux.setUp(up, version);
                // connect upper levels
                if(auxPointers[i] == null) {
                    auxPointers[i] = up;
                }
                else {
                    auxPointers[i].setRight(up, version);
                    up.setLeft(auxPointers[i], version);
                    auxPointers[i] = up;
                }
                aux = up;
            }
            current = current.getRight(version);
        }
        current = getFirst();
        while(current.getLevel() < clusterLevel) {
            current = current.getUp(version);
        }
        setDelimiter(current);
    }

    public void linkSentinelsLastCluster(int skipListHeight, SVNode lastNode, int version){
        SVNode current = lastNode;
        auxPointersLeft = new SVNode[skipListHeight+1];
        int i = 0;
        while(current != null) {
            auxPointersLeft[i] = current;
            current = current.getUp(version);
            i++;
        }
        current = getFirst();
        while(current != null && !current.isPosInf()){
            SVNode up = current;
            while(up != null){
                if(up.getRight(version) == null){
                    up.setRight(auxPointersLeft[up.getLevel()], version);
                    auxPointersLeft[up.getLevel()].setLeft(up, version);
                }
                up = up.getUp(version);
            }
            current = current.getRight(version);
        }
    }

    public boolean validate(int version) {
        // calculate the hash of the cluster delimiter node
        new SVSkipList(0.5, 0)
        .computeHashRecursivelly(delimiter, version, true);
        // validate the proof
        byte [] rootHash = calcProofHashes(proofRoot, version);

        boolean valid = rootHash != null && trustedRootHash!= null && Arrays.equals(rootHash, trustedRootHash);

        // if(!valid){
        //     if(rootHash == null) logger.info("rootHash is null");
        //     if(trustedRootHash == null) logger.info("trustedRootHash is null");
        //     if(!Arrays.equals(rootHash, trustedRootHash)) {
        //         logger.info("trustedRootHash different from rootHash, version " + 0);
        //         logger.info("Calculated roothash is " + Arrays.toString(rootHash));
        //         logger.info("trustedRootHash is " + Arrays.toString(trustedRootHash));
        //     }
        // }

        return valid;
    }

    private byte[] calcProofHashes(ProofNode node, int version) {
        if(node.getHash() != null) {
            return node.getHash();
        }
        if(node.getKey() == delimiter.getKey() && node.getLevel() == clusterLevel) {
            return delimiter.getHash();
        }
        if(node.getDown() != null){
            int right = (node.getRight() == null) ? Node.posInf : node.getRight().getKey();
            ProofNode aux = node.getDown();
            ArrayList<byte[]> hashes = new ArrayList<>();
            int concatsize = 0;
            while (aux != null && aux.getKey() < right){
                byte[] hash = calcProofHashes(aux, version);
                concatsize += hash.length;
                hashes.add(hash);
                aux = aux.getRight();
            }
            byte [] concat = new byte[concatsize];
            int i = 0;
            for(byte[] hash : hashes){
                for(byte b : hash){
                    concat[i] = b;
                    i++;
                }
            }
            node.setHash(md.digest(concat));
        }
        return node.getHash();
    }

    public void setClusterLevel(int clusterLevel) {
        this.clusterLevel = clusterLevel;
    }

    public void printV(int version){
        SVNode root = getFirst();
        System.out.println("Cluster (V): " + index);
        while(root.getDown(version) != null) {
            root = root.getDown(version);
        }
        int i=0;
        while(true){
            SVNode aux = root;
            while(aux != null) {
                System.out.print(aux + "   ");
                aux = aux.getUp(version);
            }
            System.out.println();
            root = root.getRight(version);
            i++;
            if(root == null || i >= getNumNodesBaseLevel()) break;
        }
    }

    public void printH(int version){
        SVNode root = getFirst();
        System.out.println("Cluster (H): " + index);
        while(root.getUp(version) != null) {
            root = root.getUp(version);
        }
        while(true){
            SVNode aux = root;
            while(aux != null) {
                System.out.print(aux + "   ");
                aux = aux.getRight(version);
            }
            System.out.println();
            root = root.getDown(version);
            if(root == null) break;
        }
    }

    public void printProofH(){
        ProofNode p = getProofRoot();
        ProofNode first = null;
        System.out.println("ProofH");
        while(p != null){
            if(first == null) first = p;
            System.out.print(p + " ");
            p = p.getRight();
            if(p == null){
                while(first != null){
                    if(first.getDown() != null){
                        p = first.getDown();
                        first = null;
                        System.out.println();
                        break;
                    }
                    first = first.getRight();
                }
            }
        }
        System.out.println("\n-------------");
    }

    public void printAuxPointers() {
        if(auxPointers == null) return;
        if(auxPointers.length == 0) return;
        System.out.println("\nCluster " + getIndex() + " aux ptrs:");
        for(SVNode node : auxPointers){
            System.out.println(node);
        }
    }

    public void printAuxPointersLeft() {
        if(auxPointersLeft == null) return;
        if(auxPointersLeft.length == 0) return;
        System.out.println("\nCluster " + getIndex() + " aux ptrs left:");
        for(SVNode node : auxPointersLeft){
            System.out.println(node);
        }
    }

    public void updateAuxPointers(int skipListHeight, int version) {
        auxPointers = new SVNode[skipListHeight+1];
        auxPointersLeft = new SVNode[skipListHeight+1];
        SVNode current = getFirst();
        while(current != null){
            SVNode up = current;
            while(up != null){
                auxPointers[up.getLevel()] = up;
                if(auxPointersLeft[up.getLevel()] == null) 
                    auxPointersLeft[up.getLevel()] = up;
                up = up.getUp(version);
            }
            current = current.getRight(version);
        }
    }

    public SVNode[] getAuxPointersLeft() {
        return auxPointersLeft;
    }

    public int getProofSize() {
        int size = 0;
        for(ArrayList<ProofNode> level : proof) {
            size += level.size();
        }
        return size;
    }
    public void corrupt() {
        getFirst().setValue("Byzantine value".getBytes());
        logger.info("Byzantine replica just corrupted value on cluster "+ getIndex());
    }

}