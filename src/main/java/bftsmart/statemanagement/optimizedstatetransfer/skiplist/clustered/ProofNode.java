package bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered;

public class ProofNode {
    private ProofNode right, down;
    private int key;
    private int level;
    private byte[] hash;

    public ProofNode(int key) {
        this.key = key;
    }

    public ProofNode getRight() {
        return right;
    }

    public void setRight(ProofNode right) {
        this.right = right;
    }

    public ProofNode getDown() {
        return down;
    }

    public void setDown(ProofNode down) {
        this.down = down;
    }

    public int getKey() {
        return key;
    }

    public byte[] getHash() {
        return hash;
    }

    public void setHash(byte[] hash) {
        this.hash = hash;
    }

    public int getLevel() {
        return level;
    }

    public void setLevel(int level) {
        this.level = level;
    }

    public String toString(){
        return getKey() + (getHash() != null ? "*" : "");
    }
}
