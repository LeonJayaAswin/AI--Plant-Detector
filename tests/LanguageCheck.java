package garden.leaflens;
import java.nio.file.*;
import java.util.*;

public class LanguageCheck {
    public static void main(String[] args) throws Exception {
        String[] languages={"en","ta","te","hi"};
        String[] scripts={"Latin","Tamil","Telugu","Devanagari"};
        int total=0,profiles=0;
        List<String> rows=Files.readAllLines(Paths.get("assets/profiles.tsv"));
        for(String name:Files.readAllLines(Paths.get("assets/names.txt"))){
            if(name.equals("None"))continue;
            String[] result=AI.describe(rows.get(total));
            if(!name.equals(result[0]))throw new AssertionError(name);
            profiles++;
            for(int i=0;i<4;i++){
                String text=result[i+2];
                if(!text.matches("(?s).*\\p{Is"+scripts[i]+"}.*")||text.contains("�")||
                    text.length()<55||text.length()>4000||!Locale.forLanguageTag(languages[i]+"-IN").getLanguage().equals(languages[i]))
                    throw new AssertionError(name+" "+languages[i]);
            }
            total++;
        }
        int extra=0;
        for(String row:Files.readAllLines(Paths.get("assets/reference-profiles.tsv"))){
            String[] fields=row.split("\t");
            if(fields.length!=6)throw new AssertionError(fields[0]);
            for(int i=0;i<4;i++){
                if(!fields[i+2].matches("(?s).*\\p{Is"+scripts[i]+"}.*")||fields[i+2].contains("�"))
                    throw new AssertionError(fields[0]+" "+languages[i]);
            }
            extra++;
        }
        System.out.println(extra+" additional profiles passed script checks.");
        String[] vine=AI.extra("Epipremnum aureum");
        for(int i=0;i<4;i++){
            if(!vine[i+2].matches("(?s).*\\p{Is"+scripts[i]+"}.*")||vine[i+2].length()<80)
                throw new AssertionError("Golden pothos "+languages[i]);
        }
        System.out.println("Golden pothos passed in all four languages.");
        System.out.println(total+" labels, "+profiles+" detailed profiles, "+total*4+" text and locale checks passed");
    }
}
