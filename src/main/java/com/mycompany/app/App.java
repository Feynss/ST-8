package com.mycompany.app;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class App {

    static final String TARGET_URL  = "https://www.papercdcase.com/index.php";
    static final String DATA_FILE   = "data/data.txt";
    static final String OUTPUT_DIR  = "result";
    static final String OUTPUT_NAME = "cd.pdf";

    public static void main(String[] args) throws Exception {
        CdCoverData coverData = readCoverData(Paths.get(DATA_FILE));
        coverData.print();

        String saveDir = prepareOutputDir(OUTPUT_DIR);
        WebDriver browser = launchBrowser(saveDir);

        try {
            fillForm(browser, coverData);
            String downloaded = awaitPdf(saveDir, 20_000);
            if (downloaded != null) {
                movePdf(saveDir, downloaded);
                System.out.println("Готово -> " + OUTPUT_DIR + "/" + OUTPUT_NAME);
            } else {
                System.out.println("PDF не получен");
            }
        } finally {
            Thread.sleep(1500);
            browser.quit();
        }
    }

    static CdCoverData readCoverData(Path source) throws IOException {
        if (!Files.exists(source)) {
            throw new IOException("Файл с данными не найден: " + source.toAbsolutePath());
        }

        String performer = "";
        String albumName = "";
        List<String> songList = new ArrayList<>();

        for (String row : Files.readAllLines(source)) {
            String trimmed = row.trim();
            if (trimmed.startsWith("Artist:")) {
                performer = trimmed.substring(7).trim();
            } else if (trimmed.startsWith("Title:")) {
                albumName = trimmed.substring(6).trim();
            } else if (trimmed.matches("Track \\d+:.*")) {
                songList.add(trimmed.substring(trimmed.indexOf(':') + 1).trim());
            }
        }

        return new CdCoverData(performer, albumName, songList);
    }

    static String prepareOutputDir(String dirName) throws IOException {
        Path dir = Paths.get(dirName).toAbsolutePath();
        Files.createDirectories(dir);
        System.out.println("Папка для PDF: " + dir);
        return dir.toString();
    }

    static WebDriver launchBrowser(String downloadPath) {
        Map<String, Object> chromePrefs = new HashMap<>();
        chromePrefs.put("download.default_directory",         downloadPath);
        chromePrefs.put("download.prompt_for_download",       false);
        chromePrefs.put("download.directory_upgrade",         true);
        chromePrefs.put("plugins.always_open_pdf_externally", true);
        chromePrefs.put("safebrowsing.enabled",               false);
        chromePrefs.put("safebrowsing.disable_download_protection", true);

        ChromeOptions cfg = new ChromeOptions();
        cfg.setExperimentalOption("prefs", chromePrefs);
        cfg.addArguments("--ignore-certificate-errors");
        cfg.addArguments("--disable-popup-blocking");
        cfg.addArguments("--safebrowsing-disable-download-protection");
        cfg.addArguments("--disable-safe-browsing");

        return new ChromeDriver(cfg);
    }

    static void fillForm(WebDriver browser, CdCoverData data) throws InterruptedException {
        browser.get(TARGET_URL);

        WebDriverWait pause = new WebDriverWait(browser, Duration.ofSeconds(15));
        pause.until(ExpectedConditions.presenceOfElementLocated(By.name("artist")));
        System.out.println("Страница открыта.");

        typeIntoField(browser, By.name("artist"), data.performer);
        typeIntoField(browser, By.name("title"),  data.albumName);

        for (int idx = 0; idx < data.songList.size() && idx < 16; idx++) {
            String fieldId = "track" + (idx + 1);
            try {
                typeIntoField(browser, By.name(fieldId), data.songList.get(idx));
                System.out.printf("  [%2d] %s%n", idx + 1, data.songList.get(idx));
            } catch (Exception ex) {
                System.out.println("Ошибка: " + fieldId);
            }
        }

        selectRadio(browser, "//input[@value='jewel']",  "Jewel case");
        selectRadio(browser, "//input[@value='a4']",     "A4");

        Thread.sleep(400);

        WebElement submitBtn = browser.findElement(
                By.xpath("//input[@type='submit'] | //input[@type='image']"));
        System.out.println("Отправка формы...");
        submitBtn.submit();
    }

    static void typeIntoField(WebDriver browser, By locator, String text) {
        WebElement field = browser.findElement(locator);
        field.clear();
        field.sendKeys(text);
    }

    static void selectRadio(WebDriver browser, String xpath, String label) {
        WebElement radio = browser.findElement(By.xpath(xpath));
        if (!radio.isSelected()) {
            radio.click();
            System.out.println("Выбрано: " + label);
        }
    }

    static String awaitPdf(String dir, long limitMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + limitMs;
        while (System.currentTimeMillis() < deadline) {
            File[] found = new File(dir).listFiles(f ->
                    f.isFile()
                    && f.getName().toLowerCase().endsWith(".pdf")
                    && !f.getName().endsWith(".crdownload")
                    && !f.getName().startsWith(".com.google.Chrome"));
            if (found != null && found.length > 0) {
                System.out.println("Скачан: " + found[0].getName());
                return found[0].getName();
            }
            Thread.sleep(600);
        }
        return null;
    }

    static void movePdf(String dir, String filename) throws IOException {
        File src    = new File(dir, filename);
        File target = new File(dir, OUTPUT_NAME);

        if (target.exists()) target.delete();

        if (!src.renameTo(target)) {
            Files.copy(src.toPath(), target.toPath());
            src.delete();
        }
    }

    static class CdCoverData {
        String       performer;
        String       albumName;
        List<String> songList;

        CdCoverData(String performer, String albumName, List<String> songList) {
            this.performer = performer;
            this.albumName = albumName;
            this.songList  = songList;
        }

        void print() {
            System.out.println("Исполнитель : " + performer);
            System.out.println("Альбом      : " + albumName);
            System.out.println("Треков      : " + songList.size());
        }
    }
}
