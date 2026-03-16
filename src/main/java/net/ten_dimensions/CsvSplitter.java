package net.ten_dimensions;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
 
/**
 * CSVファイルを1列目の日時（mm/dd/yyyy hh:）単位で分割するクラス。
 *
 * 入力CSV仕様:
 *   - 1行目: ヘッダー行
 *   - 1列目: "mm/dd/yyyy hh:mm:ss.nnn" 形式の日時
 *   - 2列目以降: 任意の列
 *
 * 出力:
 *   - 同じ "mm/dd/yyyy hh:" を持つ行を1ファイルにまとめる
 *   - ファイル名例: output_01-15-2024_10.csv
 *   - 各ファイルの先頭にヘッダー行を付与
 */
public class CsvSplitter {
 
    // 日時フィールドから "mm/dd/yyyy hh:" を抽出するキー長（16文字）
    // 例: "01/15/2024 10:" → 14文字
    //      mm/dd/yyyy_hh:  → 0123456789012345
    private static final int KEY_LENGTH = 14; // "mm/dd/yyyy hh:" = 14文字
 
    /**
     * CSVファイルを分割するメインメソッド。
     *
     * @param inputFilePath  入力CSVファイルのパス
     * @param outputDir      出力先ディレクトリのパス
     * @throws IOException   ファイル操作に失敗した場合
     */
    public void split(String inputFilePath, String outputDir) throws IOException {
        Path inputPath = Paths.get(inputFilePath);
        Path outputDirPath = Paths.get(outputDir);
 
        // 出力ディレクトリが存在しない場合は作成
        Files.createDirectories(outputDirPath);
 
        // 書き込み中のWriterを管理するMap（キー → BufferedWriter）
        Map<String, BufferedWriter> writers = new LinkedHashMap<>();
        String headerLine = null;
        int lineNumber = 0;
        int splitFileCount = 0;
 
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(inputPath.toFile()), StandardCharsets.UTF_8))) {
 
            String line;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
 
                // 1行目はヘッダー行として保持
                if (lineNumber == 1) {
                    headerLine = line;
                    continue;
                }
 
                // 空行はスキップ
                if (line.trim().isEmpty()) {
                    continue;
                }
 
                // 1列目（日時フィールド）を取得
                String firstField = extractFirstField(line);
                if (firstField == null || firstField.length() < KEY_LENGTH) {
                    System.err.printf("警告: %d行目の日時フィールドが不正です。スキップします: %s%n", lineNumber, line);
                    continue;
                }
 
                // "mm/dd/yyyy hh:" をキーとして抽出
                String hourKey = firstField.substring(0, KEY_LENGTH);
 
                // 対応するWriterがなければ新規作成
                if (!writers.containsKey(hourKey)) {
                    String outputFileName = buildOutputFileName(hourKey);
                    Path outputFilePath = outputDirPath.resolve(outputFileName);
                    BufferedWriter writer = new BufferedWriter(
                            new OutputStreamWriter(new FileOutputStream(outputFilePath.toFile()), StandardCharsets.UTF_8));
                    // ヘッダー行を書き込む
                    writer.write(headerLine);
                    writer.newLine();
                    writers.put(hourKey, writer);
                    splitFileCount++;
                    System.out.printf("新規ファイル作成: %s (キー: \"%s\")%n", outputFilePath, hourKey);
                }
 
                // データ行を書き込む
                writers.get(hourKey).write(line);
                writers.get(hourKey).newLine();
            }
        } finally {
            // 全Writerをクローズ
            for (Map.Entry<String, BufferedWriter> entry : writers.entrySet()) {
                try {
                    entry.getValue().close();
                } catch (IOException e) {
                    System.err.printf("警告: ファイルのクローズに失敗しました (キー: %s): %s%n", entry.getKey(), e.getMessage());
                }
            }
        }
 
        System.out.printf("%n分割完了: 入力 %d 行（ヘッダー除く）→ %d ファイル出力%n",
                lineNumber - 1, splitFileCount);
    }
 
    /**
     * 行の1列目（CSVの最初のフィールド）を取得する。
     * フィールドがダブルクォートで囲まれている場合にも対応。
     *
     * @param line CSV行文字列
     * @return 1列目の値（クォートなし）。取得できない場合は null
     */
    private String extractFirstField(String line) {
        if (line == null || line.isEmpty()) {
            return null;
        }
 
        if (line.charAt(0) == '"') {
            // ダブルクォート囲みの場合
            int endQuote = line.indexOf('"', 1);
            if (endQuote < 0) {
                return null;
            }
            return line.substring(1, endQuote);
        } else {
            // クォートなしの場合
            int commaIndex = line.indexOf(',');
            if (commaIndex < 0) {
                return line; // カンマがなければ行全体が1列目
            }
            return line.substring(0, commaIndex);
        }
    }
 
    /**
     * 時間キー（"mm/dd/yyyy hh:"）から出力ファイル名を生成する。
     * 例: "01/15/2024 10:" → "output_01-15-2024_10.csv"
     *
     * @param hourKey "mm/dd/yyyy hh:" 形式の文字列
     * @return 出力ファイル名
     */
    private String buildOutputFileName(String hourKey) {
        // "mm/dd/yyyy hh:" → ファイル名に使えない文字を置換
        // '/' → '-', ' ' → '_', ':' → 除去
        String sanitized = hourKey
                .replace('/', '-')  // mm-dd-yyyy
                .replace(' ', '_')  // _
                .replace(":", "");  // hh の末尾コロン除去
        return "output_" + sanitized + ".csv";
    }
 
    /**
     * エントリーポイント。
     *
     * 使用方法:
     *   java CsvSplitter <入力CSVファイル> <出力ディレクトリ>
     *
     * 例:
     *   java CsvSplitter data.csv ./output
     */
    public static void main(String[] args) {
        if (args.length < 2) {
            System.err.println("使用方法: java CsvSplitter <入力CSVファイル> <出力ディレクトリ>");
            System.err.println("例:       java CsvSplitter data.csv ./output");
            System.exit(1);
        }
 
        String inputFile = args[0];
        String outputDir = args[1];
 
        if (!Files.exists(Paths.get(inputFile))) {
            System.err.println("エラー: 入力ファイルが見つかりません: " + inputFile);
            System.exit(1);
        }
 
        CsvSplitter splitter = new CsvSplitter();
        try {
            splitter.split(inputFile, outputDir);
        } catch (IOException e) {
            System.err.println("エラー: " + e.getMessage());
            System.exit(1);
        }
    }
}