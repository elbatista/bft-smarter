package bftsmart.statemanagement.optimizedstatetransfer.skiplist.basic;

import java.util.Random;

public class SkipList {
    private Node head;      // First element of the top level
    private Node tail;      // Last element of the top level
    private int size;       // Total number of elements in the SkipList
    private int height;     // Height of the SkipList
    private double probability = 0.5; // Probability of promoting a node to the next level
    private Random random;  // Random number generator

    public SkipList(double probability, long seed) {
        this.probability = probability;

        // Coin toss with the seed equals to the key for deterministic construction accross different replicas
        random = new Random(seed);

        // Create -oo and +oo nodes
        Node n1 = new Node(Node.negInf, null);
        Node n2 = new Node(Node.posInf, null);

        // Link -oo and +oo nodes
        n1.setRight(n2);
        n2.setLeft(n1);

        // Initialize head and tail
        head = n1;
        tail = n2;

        // Initialize size and height
        size = 0;
        height = 0;
    }

    public int size() {
        return size;
    }

    // If the key k is found in the Skip List, search(k) will return the reference to the node containg the key k
    // If the key k is not found in the Skip List, search(k) will return the reference to the floor node containg a key that is smaller than k
    private Node search(int key) {
        Node p = head;

        while (true) {
            // Move to the right in the current list
            while (p.getRight().getKey() != Node.posInf && p.getRight().getKey() <= key) {
                p = p.getRight();
            }

            // Go down one level if possible
            if (p.getDown() != null) 
                p = p.getDown();
            else
                break;
        }

        return p;
    }

    // Returns the value associated with a key.
    public String find(int key) {
        Node p = search(key);

        if (p.getKey() == key)
            return p.getValue();
        else
            return null;
    }

    public int insert(int key, String value) {
        Node p, q;
        int i;

        p = search(key);

        // Check if key is already in the list
        if (p.getKey() == key) {
            // If key found, update the value and we are done...
            p.setValue(value);
            return 1;
        }

        // Insert q into the lowest level after Node p:
        //                  p   put q here           p        q
        //                  |     |                  |        |
		//                  V     V                  V        V        V
        // Lower level:    [ ] <------> [ ]    ==>  [ ] <--> [ ] <--> [ ]
        q = new Node(key, value); 
        q.setLeft(p);
        q.setRight(p.getRight());
        p.getRight().setLeft(q);
        p.setRight(q);

        i = 0; // Current level = 0

        while (random.nextDouble() < probability) {
            
            // Check if we need to increase the height of the -oo and +oo "pillars
            if (i >= height) {
                newTopLayer();
            }

            // Find the first left node with an UP pointer
            while (p.getUp() == null) {
                p = p.getLeft();
            }
            // make p point to the node above
            p = p.getUp();

            // Add one more (k,*) to the column
            // Schema for making the linkage:
            //             p <--> e(k,*) <--> p.right
            //                     ^
            //                     |
            //                     v
            //                     q
            Node e = new Node(key, null);   // Only key is relevant
            e.setLeft(p);
            e.setRight(p.getRight());
            e.setDown(q);
            p.getRight().setLeft(e);
            p.setRight(e);
            q.setUp(e);

            q = e; // Set q up for the next iteration
            i = i + 1; // Increase the level
        }
        size++;
        return 0;
    }

    private void newTopLayer() {
        Node p1, p2;

        // Create new header and tail nodes
        p1 = new Node(Node.negInf, null);
        p2 = new Node(Node.posInf, null);

        // Link the new header and tail nodes
        p1.setRight(p2);
        p2.setLeft(p1);
        
        p1.setDown(head);
        p2.setDown(tail);
        head.setUp(p1);
        tail.setUp(p2);

        // Update the head and tail references
        head = p1;
        tail = p2;

        height++;
    }

    public void printVertical(){
        String s = "";
        Node p = head;
        while ( p.getDown() != null ) p = p.getDown();
        while ( p != null ){
            s = getOneColumn(p);
            System.out.println(s);
            p = p.getRight();
        }
    }

    private String getOneColumn( Node p ){
        String s = "";
        while ( p != null ){
            s = s + " " + p.getKey();
            p = p.getUp();
        }
        return(s);
    }

    public void delete(int key) {

        // Find the node containing the key
        Node p = search(key);

        if (p.getKey() != key) {
            return; // Key not found, do nothing
        }

        // Delete the key from the lowest level up to the highest level using the pointers up
        while (p != null) {
            p.getLeft().setRight(p.getRight());
            p.getRight().setLeft(p.getLeft());
            p = p.getUp();
        }
        size--;
    }
}