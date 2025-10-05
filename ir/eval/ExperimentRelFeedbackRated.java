package ir.eval;

import java.io.*;
import java.util.*;
import ir.vsr.*;
import ir.utilities.*;


public class ExperimentRelFeedbackRated extends ExperimentRated {
    enum Mode { CONTROL, BINARY, RATED };

    private final int N;
    private final Mode mode;

    public ExperimentRelFeedbackRated(File corpusDir, File queryFile, File outFile,
                                        short docType, boolean stem, int N, Mode mode) throws IOException {
        super(corpusDir, queryFile, outFile, docType, stem);
        this.N = N;
        this.mode = mode;
    }

    @Override
    boolean processQuery(BufferedReader in) throws IOException {
        String query = in.readLine();
        if (query == null) return false;
        System.out.println("\nQuery " + (rpResults.size() + 1) + ": " + query);

        // Initial retrievals
        Retrieval[] retrievals = index.retrieve(query);
        System.out.println("Returned " + retrievals.length + " documents.");
        
        // Gold relevant list for this query
        ArrayList<String> correctRetrievals = new ArrayList<String>();
        ratingsMap.clear();
        getCorrectRatedRetrievals(in, correctRetrievals);

        // Choose Top-N for simulated feedback
        int nFeedback = Math.min(N, retrievals.length);
        Set<DocumentReference> feedbackDocs = new HashSet<DocumentReference>();
        List<String> posNames = new ArrayList<String>();
        List<String> newNames = new ArrayList<String>();

        Retrieval[] finalResults = retrievals;

        if (mode == Mode.CONTROL) {
            for (int i = 0; i < nFeedback; i++) feedbackDocs.add(retrievals[i].docRef);
            System.out.println("Feedback: CONTROL mode (no query revision). Removing top " + nFeedback + " retrievals.");
        } else {
            HashMapVector qVec = (new TextStringDocument(query, index.stem)).hashMapVector();
            FeedbackRated fd = new FeedbackRated(qVec, retrievals, index);

            for (int i = 0; i < nFeedback; i++) {
                Retrieval r = retrievals[i];
                String fname = r.docRef.file.getName();
                double rating = correctRetrievals.contains(fname) ? ratingsMap.get(fname).doubleValue() : 0.0;
                if (mode == Mode.BINARY) rating = (rating > 0.0) ? 1.0 : -1.0;

                fd.addRated(i + 1, rating);
                feedbackDocs.add(r.docRef);
                if (rating > 0) posNames.add(fname);
                else if (rating < 0) newNames.add(fname);
            }

            System.out.println("Feedback:");
            System.out.println("Positive docs: " + posNames);
            System.out.println("Negative docs: " + newNames);
            System.out.println("Executing New Expanded and Reweighted Query: ");

            HashMapVector newQ = fd.newQuery();
            finalResults = index.retrieve(newQ);
        }

        Set<String> feedbackNames = new HashSet<String>();
        for (DocumentReference d : feedbackDocs) feedbackNames.add(d.file.getName());

        // Filter ranked list
        List<Retrieval> residualList = new ArrayList<Retrieval>(finalResults.length);
        for (Retrieval r : finalResults) {
            if (!feedbackDocs.contains(r.docRef)) residualList.add(r);
        }

        Retrieval[] residual = residualList.toArray(new Retrieval[0]);

        // Filter gold list
        ArrayList<String> residualGold = new ArrayList<String>(correctRetrievals.size());
        for (String name : correctRetrievals) {
        if (!feedbackNames.contains(name)) residualGold.add(name);
        }

        // 6) Evaluate (RP + NDCG) on residuals
        rpResults.add(evalRetrievals(residual, residualGold));
        UpdateNDCG(residual, residualGold);

        // Expect a blank line after each query block
        String blank = in.readLine();
        if (!(blank == null || blank.trim().equals(""))) {
            System.out.println("\nCould not find blank line after query, bad queryFile format");
            System.exit(1);
        }
        return true;   
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 4) {
            System.err.println("Usage: java ir.eval.ExperimentRelFeedbackRated [FLAGS] <CORPUS> <QUERIES_RATED> <OUTFILE> <N>");
            System.err.println("FLAGS: -html -stem [-control | -binary]");
            System.exit(1);
        }

        // Last 4 arguments are mandatory positional
        int N = Integer.parseInt(args[args.length - 1]);
        String outPath = args[args.length - 2];
        String queriesPath = args[args.length - 3];
        String corpusPath = args[args.length - 4];

        // Parse flags in args[0..len-5]
        short docType = DocumentIterator.TYPE_TEXT;
        boolean stem = false;
        Mode mode = Mode.RATED;

        for (int i = 0; i <= args.length - 5; i++) {
        String flag = args[i];
        if (flag.equals("-html"))       docType = DocumentIterator.TYPE_HTML;
        else if (flag.equals("-stem"))  stem = true;
        else if (flag.equals("-control")) mode = Mode.CONTROL;
        else if (flag.equals("-binary"))  mode = Mode.BINARY;
        else
            throw new IllegalArgumentException("Unknown flag: " + flag);
        }

        ExperimentRelFeedbackRated exper = new ExperimentRelFeedbackRated(
            new File(corpusPath),
            new File(queriesPath),
            new File(outPath),
            docType,
            stem,
            N,
            mode
        );

        // Produce RP curve + NDCG (files: outFile, outFile.gplot, outFile.ndcg, outFile.ndcg.gplot)
        exper.makeRpCurve();
        exper.makeNDCGtable();
    }
}