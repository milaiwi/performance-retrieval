package ir.vsr;

import java.io.*;
import java.util.*;
import java.lang.*;

import ir.utilities.*;
import ir.classifiers.*;



public class InvertedIndexRated extends InvertedIndex {
    public InvertedIndexRated(File dirFile, short docType, boolean stem, boolean feedback) {
        super(dirFile, docType, stem, feedback);
    }

    public InvertedIndexRated(List<Example> examples) {
        super(examples);
    }


  /** Same as base, but instantiate FeedbackRated to accept real-valued ratings. */
  @Override
  public void presentRetrievals(HashMapVector queryVector, Retrieval[] retrievals) {
    if (showRetrievals(retrievals)) {
      FeedbackRated fdback = null;
      if (feedback)
        fdback = new FeedbackRated(queryVector, retrievals, this);

      int currentPosition = MAX_RETRIEVALS;
      int showNumber = 0;

      do {
        String command = UserInput.prompt("\n Enter command:  ");
        if (command.equals("")) break;

        if (command.equals("m")) {
          printRetrievals(retrievals, currentPosition);
          currentPosition += MAX_RETRIEVALS;
          continue;
        }

        if (command.equals("r") && feedback) {
          if (fdback.isEmpty()) {
            System.out.println("Need to first view some documents and provide feedback.");
            continue;
          }
          System.out.println("Positive docs: " + fdback.goodDocRefs +
              "\nNegative docs: " + fdback.badDocRefs);
          System.out.println("Executing New Expanded and Reweighted Query: ");
          queryVector = fdback.newQuery();
          retrievals = retrieve(queryVector);
          fdback.retrievals = retrievals;
          if (showRetrievals(retrievals)) continue; else break;
        }

        try {
          showNumber = Integer.parseInt(command);
        } catch (NumberFormatException e) {
          System.out.println("Unknown command.");
          System.out.println("Enter `m' to see more, a number to show the nth document, nothing to exit.");
          if (feedback && !fdback.isEmpty())
            System.out.println("Enter `r' to use any feedback given to `redo' with a revised query.");
          continue;
        }

        if (showNumber > 0 && showNumber <= retrievals.length) {
          System.out.println("Showing document " + showNumber + " in the " + Browser.BROWSER_NAME + " window.");
          Browser.display(retrievals[showNumber - 1].docRef.file);
          if (feedback && !fdback.haveFeedback(showNumber))
            fdback.getFeedback(showNumber);
        } else {
          System.out.println("No such document number: " + showNumber);
        }
      } while (true);
    }
  }

  public static void main(String[] args) {
    String dirName = args[args.length - 1];
    short docType = DocumentIterator.TYPE_TEXT;
    boolean stem = false, feedback = false;

    for (int i = 0; i < args.length - 1; i++) {
      String flag = args[i];
      if (flag.equals("-html"))       docType = DocumentIterator.TYPE_HTML;
      else if (flag.equals("-stem"))  stem = true;
      else if (flag.equals("-feedback")) feedback = true;
      else throw new IllegalArgumentException("Unknown flag: " + flag);
    }

    InvertedIndex index = new InvertedIndexRated(new File(dirName), docType, stem, feedback);
    index.processQueries();
  }
}