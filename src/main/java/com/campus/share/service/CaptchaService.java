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
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 点选式图片验证码：在图片上随机放置若干汉字，要求用户按指定顺序点击目标字。
 * 字符做旋转、斜切和波纹扭曲，位置更分散，字库混入较多 GBK 生僻字。
 */
@Service
public class CaptchaService {

    private static final String SESSION_KEY = "CAPTCHA_DATA";

    /** 常用字库，保证用户可以读得出来。 */
    private static final String COMMON_CHAR_POOL =
            "的一是在了不和有大这主中人上为们地个用工时要动国产以我到他会作来分生对于学下级就年阶义发成部民可出能方进同行面说种过命度革而多子后自社加小机也经力线本电高量长党得实家定深法表着水理化争现所二起政三好十战无农使性前等反体合斗路图把结第里正新开论之物从当两些还天资事队批如应形想制心样干都向变关点育重其思与间内去因件日利相由压员气业代全组数果期导平各基或月毛然问比展那它最及外没看治提五解系林者米群头意只明四道马认次文通但条较克又公孔领军流入接席位情运器并飞原油放立题质指建区验活众很教决特此常石强极土少已根共直团统式转别造切九你取西持总料连任志观调七么山程百报更见必真保热委手改管处己将修支识病象几先老光专什六型具示复安带每东增则完风回南广劳轮科北打积车计给节做务被整联步类集号列温装即毫知轴研单色坚据速防史拉世设达尔场织历花受求传口断况采精金界品判参层止边清至万确究书术状厂须离再目海交权且儿青才证越际八试规斯近注办布门铁需走议县兵固除般引齿千胜细影济白格效置推空配刀叶率述今选养德话查差半敌始片施响收华觉备名红续均药标记难存测士身紧液派准斤角降维板许破述技消底床田势端感往神便贺村构照容非搞亚磨族火段算适讲按值美态黄易彪服早班麦削信排台声该击素张密害侯草何树肥继右属市严径螺检左页抗苏显苦英快称坏移约巴材省黑武培著河帝仅针怎植京助升王眼她抓含苗副杂普谈围食射源例致酸旧却充足短划剂宣环落首尺波承粉践府鱼随考刻靠够满夫失包住促枝局菌杆周护岩师举曲春元超负砂封换太模贫减阳扬江析亩木言球朝医校古呢语远命维停丰章初洲野多足露世通";

    /** 相对少见但仍属于 GBK、常见中文字体可正常显示的字，增加机器识别难度。 */
    private static final String RARE_CHAR_POOL =
            "彧翀翊翎翙翚翛耆耄耋亓仉仝氐仡仫钇钐芃芄芊芎芑芗苡苜茕茚荛荜荞荠荩荭莜莠莪荻焱淼垚犇骉羴燚";

    private static final List<String> COMMON_CHARS = buildCharPool(COMMON_CHAR_POOL);
    private static final List<String> RARE_CHARS = buildCharPool(RARE_CHAR_POOL);

    private static final String[] FONT_FAMILIES = {
            "Microsoft YaHei", "SimSun", "SimHei", "KaiTi", "FangSong"
    };

    private static List<String> buildCharPool(String pool) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (char c : pool.toCharArray()) {
            set.add(String.valueOf(c));
        }
        return new ArrayList<>(set);
    }

    private static final int WIDTH = 320;
    private static final int HEIGHT = 160;
    /** 点击校验容差（像素） */
    private static final int TOLERANCE = 38;

    public CaptchaData generate() {
        SecureRandom rnd = new SecureRandom();

        // 3 个生僻字 + 3 个常用字，打乱后展示
        List<String> rarePool = new ArrayList<>(RARE_CHARS);
        List<String> commonPool = new ArrayList<>(COMMON_CHARS);
        Collections.shuffle(rarePool, rnd);
        Collections.shuffle(commonPool, rnd);

        // 依次从两个字库取字并去重，避免生僻字与常用字重叠导致同一个字重复出现
        LinkedHashSet<String> picked = new LinkedHashSet<>();
        for (String c : rarePool) {
            if (picked.size() >= 3) {
                break;
            }
            picked.add(c);
        }
        for (String c : commonPool) {
            if (picked.size() >= 6) {
                break;
            }
            picked.add(c);
        }
        List<String> shown = new ArrayList<>(picked);
        Collections.shuffle(shown, rnd);

        // 从 6 个里随机选 3 个作为目标字（随机顺序）
        List<String> targets = new ArrayList<>(shown);
        Collections.shuffle(targets, rnd);
        targets = new ArrayList<>(targets.subList(0, 3));

        BufferedImage img = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0xF5F7FA));
        g.fillRect(0, 0, WIDTH, HEIGHT);

        // 背景干扰线
        g.setColor(new Color(0xDCDCDC));
        for (int i = 0; i < 8; i++) {
            g.drawLine(rnd.nextInt(WIDTH), rnd.nextInt(HEIGHT),
                    rnd.nextInt(WIDTH), rnd.nextInt(HEIGHT));
        }

        int margin = 28;
        int cellW = (WIDTH - margin * 2) / 3;
        int cellH = (HEIGHT - margin * 2) / 2;

        Map<String, int[]> positions = new LinkedHashMap<>();
        for (int i = 0; i < shown.size(); i++) {
            int col = i % 3;
            int row = i / 3;
            // 两行错位排列，并加大随机偏移，让字符分布更散
            int rowOffset = row == 1 ? 18 : -10;
            int cx = margin + col * cellW + cellW / 2 + rowOffset + rnd.nextInt(36) - 18;
            int cy = margin + row * cellH + cellH / 2 + rnd.nextInt(30) - 15;
            cx = clamp(cx, 34, WIDTH - 34);
            cy = clamp(cy, 36, HEIGHT - 36);

            String ch = shown.get(i);
            drawDistortedChar(g, ch, cx, cy, rnd);
            positions.put(ch, new int[]{cx, cy});
        }

        // 少量前景噪点，进一步干扰自动识别
        g.setColor(new Color(0xC8C8C8));
        for (int i = 0; i < 14; i++) {
            int x = rnd.nextInt(WIDTH);
            int y = rnd.nextInt(HEIGHT);
            g.fillOval(x, y, 2, 2);
        }
        g.dispose();

        byte[] imageBytes;
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(img, "png", out);
            imageBytes = out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("生成验证码图片失败", e);
        }

        // 按目标字的先后顺序保存坐标，避免以字符为键时同字互相覆盖
        List<int[]> targetPositions = new ArrayList<>();
        for (String t : targets) {
            targetPositions.add(positions.get(t));
        }

        String tip = "请依次点击：" + String.join("、", targets);
        return new CaptchaData(imageBytes, targets, targetPositions, tip);
    }

    /** 旋转 + 斜切 + 横向波纹切片，模拟轻微扭曲的手写效果。 */
    private void drawDistortedChar(Graphics2D g, String ch, int cx, int cy, SecureRandom rnd) {
        int size = 30 + rnd.nextInt(11);
        int box = 64;

        String family = FONT_FAMILIES[rnd.nextInt(FONT_FAMILIES.length)];
        int style = rnd.nextBoolean() ? Font.PLAIN : Font.BOLD;
        Font font = new Font(family, style, size);

        BufferedImage tmp = new BufferedImage(box, box, BufferedImage.TYPE_INT_ARGB);
        Graphics2D tg = tmp.createGraphics();
        tg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        tg.setFont(font);

        FontMetrics fm = tg.getFontMetrics();
        int x = (box - fm.stringWidth(ch)) / 2;
        int y = (box - fm.getHeight()) / 2 + fm.getAscent();

        tg.setColor(new Color(30 + rnd.nextInt(90), 30 + rnd.nextInt(90), 30 + rnd.nextInt(90)));
        tg.translate(box / 2.0, box / 2.0);
        tg.rotate(rnd.nextDouble() * 0.9 - 0.45);
        tg.shear(rnd.nextDouble() * 0.5 - 0.25, rnd.nextDouble() * 0.16 - 0.08);
        tg.translate(-box / 2.0, -box / 2.0);
        tg.drawString(ch, x, y);
        tg.dispose();

        int strip = 6;
        int left = cx - box / 2;
        int top = cy - box / 2;
        for (int y0 = 0; y0 < box; y0 += strip) {
            int h = Math.min(strip, box - y0);
            int shift = rnd.nextInt(5) - 2;
            g.drawImage(tmp,
                    left + shift, top + y0,
                    left + box + shift, top + y0 + h,
                    0, y0, box, y0 + h, null);
        }
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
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
        private final List<int[]> targetPositions;
        private final String tip;

        public CaptchaData(byte[] image, List<String> targets, List<int[]> targetPositions, String tip) {
            this.image = image;
            this.targets = targets;
            this.targetPositions = targetPositions;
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
                    int[] pos = targetPositions.get(i);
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
