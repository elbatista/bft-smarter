package bftsmart.statemanagement.optimizedstatetransfer.skiplist.selfvalidated;

import java.nio.ByteBuffer;
import java.util.TreeMap;
import org.apache.commons.lang3.ArrayUtils;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.basic.Node;

public class SVNode {
    private int key;
    private byte[] value;
    private int version;
    private byte[] hash;
    // private SVNode[] left, right, up, down;
    private TreeMap<Integer, SVNode> left, right, up, down;
    private int level;
    private TreeMap<Integer, Integer> height; // how many nodes above this one (only for SENTINEL nodes in the base level)
    private int height2; // how many nodes above this one (only for nodes in the base level)
    private boolean deleted = false;

    public SVNode(int key, byte[] value, int level, int version) {
        // super(key, value, version, maxVersions, false);
        this.key = key;
        this.value = value;
        this.version = version;
        this.level = level;
        this.height = new TreeMap<>();
        this.height.put(0, 0);
        this.left = new TreeMap<>();
        this.right = new TreeMap<>();
        this.up = new TreeMap<>();
        this.down = new TreeMap<>();
    }

    public SVNode(int key, byte[] value, int level, int version, int height) {
        this(key, value, level, version);
        if(isSentinel()) this.height.put(version, height);
        else this.height2 = height;
    }

    public int getKey() {
        return key;
    }

    public byte[] getValue() {
        return value;
    }

    public void setValue(byte[] value) {
        this.value = value;
    }

    public int getVersion() {
        return version;
    }

    public void logicalDelete() {
        deleted = true;
    }

    public boolean isDeleted() {
        return deleted;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof SVNode)) return false;
        SVNode n = (SVNode) o;
        return n.getKey() == getKey() && n.getLevel() == getLevel();
    }

    public int getHeight(int v) {
        if(isSentinel()) return height.get(v);
        return height2;
    }

    public void setHeight(int height, int v) {
        if(isSentinel()) this.height.put(v, height);
        else this.height2 = height;
    }

    public void incrementHeight(int v) {
        if(isSentinel())
            // height[v]++;
            this.height.put(v, (this.height.get(v)+1));
        else
            height2++;
    }

    public void setHash(byte [] hash) {
        this.hash = hash;
    }

    public int getLevel() {
        return level;
    }

    public byte [] getHash() {
        return hash;
    }

    public SVNode getUp(int version) {
        int v = version;
        SVNode n = up.get(v);
        while(v > getVersion() && n == null) n = up.get(--v);
        return n;
    }

    public void setUp(SVNode up, int version) {
        this.up.put(version, up);
    }

    public SVNode getDown(int version) {
        int v = version;
        SVNode n = down.get(v);
        while(v > getVersion() && n == null) n = down.get(--v);
        return n;
    }

    public void setDown(SVNode down, int version) {
        this.down.put(version, down);
    }

    public SVNode getLeft(int version)  {
        int v = version;
        SVNode n = left.get(v);
        while(v > getVersion() && n == null) n = left.get(--v);
        return n;
    }

    public void setLeft(SVNode left, int version) {
        this.left.put(version, left);
    }

    public SVNode getRight(int version)  {
        int v = version;
        SVNode n = right.get(v);
        while(v > getVersion() && n == null) n = right.get(--v);
        return n;
    }

    public void setRight(SVNode right, int version) {
        this.right.put(version, right);
    }

    public String keyStringSimpl() {
        return keyString() + "l"+getLevel()+"v"+getVersion();//
    }

    private String keyString(){
        if(getKey() == Node.posInf) return "+oo";
        if(getKey() == Node.negInf) return "-oo"; 
        return getKey()+"";
    }

    public String toString(){
        
        String s = keyStringSimpl();

        if(getValue() == null) s += "nil";

        // s+="[";
        // int i = 0;
        // for(SVNode n : right){
        //     if (n != null) s += ""+i+" > "+n.keyStringSimpl()+", "; 
        //     i++;
        // }
        // s+="]";

        // s+="[";
        // i = 0;
        // for(SVNode n : left){
        //     if (n != null) s += ""+i+" < "+n.keyStringSimpl()+", "; 
        //     i++;
        // }
        // s+="]";

        return (isDeleted()? "[DELETED] " : "") + "SV{"+s+"} ";
    }

    public byte[] getBytes() {
        // return ByteBuffer.allocate(4).putInt(getKey()).array();
        // ByteBuffer buffer = ByteBuffer.allocate(Integer.BYTES);
        // buffer.putInt(getKey());
        // buffer.rewind();
        byte[] key = ByteBuffer.allocate(4).putInt(getKey()).array();
        byte[] value = getValue();
        return ArrayUtils.addAll(key, value);

        // int valueLength = 0;
        // if(value != null) {
        //     valueLength = value.length;
        // }
        // byte[] concat = new byte[key.length + valueLength];
        // ByteBuffer buffer2 = ByteBuffer.wrap(concat);
        // buffer2.put(key);
        // if(valueLength > 0) buffer2.put(value);
        // concat = buffer2.array();
        // return concat;
    }

    public boolean isSentinel() {
        return isNegInf() || isPosInf();
    }

    public boolean isPosInf() {
        return getKey() == Integer.MAX_VALUE;
    }

    public boolean isNegInf() {
        return getKey() == Integer.MIN_VALUE;
    }
}
