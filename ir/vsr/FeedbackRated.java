package ir.vsr;

import java.util.*;

import ir.utilities.*;
import ir.classifiers.*;

/**
 * Continuous relevance-rated feedback.
 * Ratings r are in [-1, 1].
 * Ide regular update (from lecture):
 * q' = alpha * q
 * + beta * sum(r_i * d_i)
 * - gamma * sum(r_i * d_i)
 * where d_i is the document vector for the i-th document.
 */
public class FeedbackRated extends Feedback {
    
    // Store ratings by showNumber (1-based index)
    protected final Map<Integer, Double> goodDocs = new HashMap<>();
    protected final Map<Integer, Double> badDocs = new HashMap<>();

    public FeedbackRated(HashMapVector queryVector, Retrieval[] retrievals, InvertedIndex index) {
        super(queryVector, retrievals, index);
    }

    // Rate a shown document number with a reval value in [-1, 1]
    public void addRated(int showNumber, double rating) {
        // Clamp the rating to [-1, 1]
        if (rating > 1.0) rating = 1.0;
        if (rating < -1.0) rating = -1.0;
        
        // Remove existing rating if present
        goodDocs.remove(showNumber);
        badDocs.remove(showNumber);
        
        // Clear binary lists for the document being rated
        DocumentReference docRef = retrievals[showNumber - 1].docRef;
        goodDocRefs.remove(docRef);
        badDocRefs.remove(docRef);
        
        if (rating > 0) {
            // Positive rating
            goodDocs.put(showNumber, rating);
            goodDocRefs.add(docRef);
        } else if (rating < 0) {
            // Negative rating (store magnitude for easier calculation)
            badDocs.put(showNumber, -rating);
            badDocRefs.add(docRef);
        }
    }

    // Has the user rated this shown item yet?
    @Override
    public boolean haveFeedback(int showNumber) {
        DocumentReference docRef = retrievals[showNumber - 1].docRef;
        return goodDocRefs.contains(docRef) || badDocRefs.contains(docRef);
    }

    // Prompt the user for a continuous rating and store it.
    @Override
    public void getFeedback(int showNumber) {
        DocumentReference docRef = retrievals[showNumber - 1].docRef;
        String s = UserInput.prompt("Is document #" + showNumber + ":" + docRef.file.getName() + 
                                    " relevant? Enter rating in [-1, 1] (positive=relevant, negative=irrelevant, 0=neutral): ");
        try {
            String trimmedS = s.trim();            
            String[] parts = trimmedS.split("\\s+");
            String ratingToken = parts[parts.length - 1];
            
            double r = Double.parseDouble(ratingToken);
            
            addRated(showNumber, r);
            System.out.println("Recorded rating " + MoreMath.roundTo(r, 3) + " for #" + showNumber + " (" +
                            docRef.file.getName() + ')');
        } catch (NumberFormatException nfe) {
            // For cases like just pressing Enter (empty string)
            System.out.println("Bad number. No rating recorded.");
        } catch (ArrayIndexOutOfBoundsException e) {
            // For an empty string resulting in no parts
            System.out.println("Bad number. No rating recorded.");
        }
    }

    // True if no feedback collected.
    @Override
    public boolean isEmpty() {
        return goodDocs.isEmpty() && badDocs.isEmpty();
    }

    /**
     * Build updated query vector using Ide Regular with per-doc ratings.
     * Aligned with the original binary Feedback's normalization logic.
     */
    @Override
    public  HashMapVector newQuery() {
        // Start the query as a copy of the original
        HashMapVector updated = scaleCopy(queryVector, ALPHA);

        // Positive docs: + beta * sum(r_i * d_i)
        for (Map.Entry<Integer, Double> entry : goodDocs.entrySet()) {
            int showNum = entry.getKey();
            double r = entry.getValue(); // Rating (0, 1]
            DocumentReference dref = retrievals[showNum - 1].docRef;
            
            // Get the document vector from the Document object (necessary for maxWeight())
            Document doc = dref.getDocument(invertedIndex.docType, invertedIndex.stem);
            HashMapVector dvec = doc.hashMapVector();
            
            // Normalize dvec by maxWeight, and multiply by BETA and rating 'r'
            double scale = (BETA * r) / dvec.maxWeight();
            addScaledInPlace(updated, dvec, scale);
        }

        // Negative docs: - gamma * sum(|r_j| * d_j)
        for (Map.Entry<Integer, Double> entry : badDocs.entrySet()) {
            int showNum = entry.getKey();
            double mag = entry.getValue(); // Magnitude of rating (0, 1]
            DocumentReference dref = retrievals[showNum - 1].docRef;
            
            // Get the document vector from the Document object
            Document doc = dref.getDocument(invertedIndex.docType, invertedIndex.stem);
            HashMapVector dvec = doc.hashMapVector();
            
            // Normalize dvec by maxWeight, and multiply by GAMMA and rating magnitude 'mag'
            double scale = (GAMMA * mag) / dvec.maxWeight();
            addScaledInPlace(updated, dvec, -scale);
        }

        return updated;
    }

    // Return alpha * v (new HashMapVector)
    private static HashMapVector scaleCopy(HashMapVector v, double alpha) {
        HashMapVector out = new HashMapVector();
        for (Map.Entry<String, Weight> e : v.entrySet()) {
            out.increment(e.getKey(), e.getValue().getValue() * alpha);
        }
        return out;
    }

    // updated += scale * vec (element-wise on token weights)
    private static void addScaledInPlace(HashMapVector updated, HashMapVector vec, double scale) {
        if (scale == 0.0) return;
        for (Map.Entry<String, Weight> e : vec.entrySet()) {
            updated.increment(e.getKey(), e.getValue().getValue() * scale);
        }
    }
}