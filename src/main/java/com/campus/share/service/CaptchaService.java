package com.campus.share.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 点选式图片验证码：在图片上随机放置若干汉字，要求用户按指定顺序点击目标字。
 */
@Service
public class CaptchaService {

    private static final String SESSION_KEY = "CAPTCHA_DATA";

    /**
     * 验证码字库（约 300 字，含常用字与生僻字）。
     * 生僻字用于提高自动化识别难度，兼顾演示性。
     */
    private static final String CHAR_POOL =
            "的一是在了不和有大这主中人上为们地个用工时要动国产以我到他会作来分生对于学下级就年阶义发成部民可出能方进同行面说种过命度革而多子后自社加小机也经力线本电高量长党得实家定深法表着水理化争现所二起政三好十战无农使性前等反体合斗路图把结第里正新开论之物从当两些还天资事队批如应形想制心样干都向变关点育重其思与间内去因件日利相由压员气业代全组数果期导平各基或月毛然问比展那它最及外没看治提五解系林者米群头意只明四道马认次文通但条较克又公孔领军流入接席位情运器并飞原油放立题质指建区验活众很教决特此常石强极土少已根共直团统式转别造切九你取西持总料连任志观调七么山程百报更见必真保热委手改管处己将修支识病象几先老光专什六型具示复安带每东增则完风回南广劳轮科北打积车计给节做务被整联步类集号列温装即毫知轴研单色坚据速防史拉世设达尔场织历花受求传口断况采精金界品判参层止边清至万确究书术状厂须离再目海交权且儿青才证越际八试规斯近注办布门铁需走议县兵固除般引齿千胜细影济白格效置推空配刀叶率述今选养德话查差半敌始片施响收华觉备名红续均药标记难存测士身紧液派准斤角降维板许破述技消底床田势端感往神便贺村构照容非搞亚磨族火段算适讲按值美态黄易彪服早班麦削信排台声该击素张密害侯草何树肥继右属市严径螺检左页抗苏显苦英快称坏移约巴材省黑武培著河帝仅针怎植京助升王眼她抓含苗副杂普谈围食射源例致酸旧却充足短划剂宣环落首尺波承粉践府鱼随考刻靠够满夫失包住促枝局菌杆周护岩师举曲春元超负砂封换太模贫减阳扬江析亩木言球朝医校古呢语远命维停丰章初洲野多足露世通";

    private static final List<String> CHARS = buildCharPool();

    private static List<String> buildCharPool() {
        // 使用 LinkedHashSet 去重，保证 6 个展示字互不重复，避免坐标覆盖
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
        for (char c : CHAR_POOL.toCharArray()) {
            set.add(String.valueOf(c));
        }
        return new ArrayList<>(set);
    }

    private static final int WIDTH = 320;
    private static final int HEIGHT = 160;
    /** 点击校验容差（像素） */
    private static final int TOLERANCE = 38;

    public CaptchaData generate() {
        Random rnd = new Random();

        // 1. 随机选 6 个不重复汉字
        List<String> pool = new ArrayList<>(CHARS);
        Collections.shuffle(pool);
        List<String> shown = new ArrayList<>(pool.subList(0, 6));

        // 2. 从 6 个里随机选 3 个作为目标字（随机顺序）
        List<String> targets = new ArrayList<>(shown);
        Collections.shuffle(targets);
        targets = new ArrayList<>(targets.subList(0, 3));

        // 3. 绘制图片
        BufferedImage img = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0xF5F7FA));
        g.fillRect(0, 0, WIDTH, HEIGHT);

        // 干扰线
        g.setColor(new Color(0xDDDDDD));
        for (int i = 0; i < 6; i++) {
            g.drawLine(rnd.nextInt(WIDTH), rnd.nextInt(HEIGHT),
                    rnd.nextInt(WIDTH), rnd.nextInt(HEIGHT));
        }

        g.setFont(new Font("Microsoft YaHei", Font.BOLD, 34));
        FontMetrics fm = g.getFontMetrics();
        int margin = 45;
        int cellW = (WIDTH - margin * 2) / 3;
        int cellH = (HEIGHT - margin * 2) / 2;

        Map<String, int[]> positions = new LinkedHashMap<>();
        for (int i = 0; i < shown.size(); i++) {
            int col = i % 3;
            int row = i / 3;
            int cx = margin + col * cellW + cellW / 2 + rnd.nextInt(24) - 12;
            int cy = margin + row * cellH + cellH / 2 + rnd.nextInt(24) - 12;
            g.setColor(new Color(rnd.nextInt(120) + 60, rnd.nextInt(120) + 60, rnd.nextInt(120) + 60));
            String ch = shown.get(i);
            int w = fm.stringWidth(ch);
            int asc = fm.getAscent();
            g.drawString(ch, cx - w / 2, cy - asc / 2 + fm.getAscent() / 2);
            positions.put(ch, new int[]{cx, cy});
        }
        g.dispose();

        byte[] imageBytes;
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(img, "png", out);
            imageBytes = out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("生成验证码图片失败", e);
        }

        String tip = "请依次点击：" + String.join("、", targets);
        return new CaptchaData(imageBytes, targets, positions, tip);
    }

    public void save(HttpSession session, CaptchaData data) {
        session.setAttribute(SESSION_KEY, data);
    }

    public CaptchaData getCurrent(HttpSession session) {
        return (CaptchaData) session.getAttribute(SESSION_KEY);
    }

    public void clear(HttpSession session) {
        session.removeAttribute(SESSION_KEY);
    }

    /** 校验验证码（一次性使用，校验后立即失效）。 */
    public boolean verify(HttpServletRequest request, HttpSession session) {
        CaptchaData data = getCurrent(session);
        if (data == null) {
            return false;
        }
        String raw = request.getParameter("captcha");
        boolean ok = data.verify(raw);
        clear(session);
        return ok;
    }

    public static class CaptchaData {
        private final byte[] image;
        private final List<String> targets;
        private final Map<String, int[]> positions;
        private final String tip;

        public CaptchaData(byte[] image, List<String> targets, Map<String, int[]> positions, String tip) {
            this.image = image;
            this.targets = targets;
            this.positions = positions;
            this.tip = tip;
        }

        public byte[] getImage() {
            return image;
        }

        public String getTip() {
            return tip;
        }

        boolean verify(String json) {
            if (json == null || json.isBlank()) {
                return false;
            }
            try {
                List<int[]> clicks = parse(json);
                if (clicks.size() != targets.size()) {
                    return false;
                }
                for (int i = 0; i < targets.size(); i++) {
                    int[] pos = positions.get(targets.get(i));
                    int[] click = clicks.get(i);
                    if (Math.abs(click[0] - pos[0]) > TOLERANCE
                            || Math.abs(click[1] - pos[1]) > TOLERANCE) {
                        return false;
                    }
                }
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        /** 解析 [[x1,y1],[x2,y2],...] */
        private List<int[]> parse(String json) {
            String s = json.replaceAll("\\s+", "");
            if (!s.startsWith("[[") || !s.endsWith("]]")) {
                throw new IllegalArgumentException("格式错误");
            }
            s = s.substring(2, s.length() - 2);
            List<int[]> result = new ArrayList<>();
            if (s.isEmpty()) {
                return result;
            }
            String[] pairs = s.split("\\],\\[");
            for (String p : pairs) {
                String[] xy = p.split(",");
                result.add(new int[]{Integer.parseInt(xy[0]), Integer.parseInt(xy[1])});
            }
            return result;
        }
    }
}
