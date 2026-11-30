package org.example.socket;

import javax.swing.*;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.*;
import java.io.File;
import java.util.Locale;

final class ModernUi {
    static final Color INK = new Color(24, 39, 53), ACCENT = new Color(0, 117, 101), SURFACE = new Color(244, 247, 247), LINE = new Color(222, 230, 230);
    static final Color SELECTED_BACKGROUND = new Color(218, 242, 235);
    static final Color SELECTED_FOREGROUND = new Color(0, 85, 74);
    static final Color LIGHT_BACKGROUND = new Color(249, 249, 249);
    static final Color NEUTRAL_BORDER = new Color(216, 216, 216);
    static final Color PALE_GRAY = new Color(238, 238, 238);
    private ModernUi() {}
    static void install() {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
        UIManager.put("Panel.background", Color.WHITE);
        UIManager.put("Label.foreground", INK);
        UIManager.put("Table.selectionBackground", new Color(218, 242, 235));
        UIManager.put("Table.selectionForeground", INK);
        UIManager.put("Table.gridColor", LINE);
        UIManager.put("TextField.background", Color.WHITE);
        UIManager.put("ProgressBar.foreground", ACCENT);
        UIManager.put("ScrollBar.width", 10);
    }
    static JScrollPane scroll(Component view) {
        JScrollPane pane = new JScrollPane(view);
        pane.setBorder(BorderFactory.createEmptyBorder());
        pane.getViewport().setBackground(Color.WHITE);
        for (JScrollBar bar : new JScrollBar[]{pane.getVerticalScrollBar(), pane.getHorizontalScrollBar()}) {
            bar.setUI(new BasicScrollBarUI() {
                @Override protected JButton createDecreaseButton(int orientation) { return zero(); }
                @Override protected JButton createIncreaseButton(int orientation) { return zero(); }
                private JButton zero() { JButton b = new JButton(); b.setPreferredSize(new Dimension(0,0)); return b; }
                @Override protected void paintTrack(Graphics g, JComponent c, Rectangle r) { g.setColor(Color.WHITE); g.fillRect(r.x,r.y,r.width,r.height); }
                @Override protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
                    if (r.isEmpty() || !c.isEnabled()) return;
                    Graphics2D q=(Graphics2D)g.create(); q.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                    q.setColor(isThumbRollover()?new Color(130,153,153):new Color(195,209,209));
                    q.fillRoundRect(r.x+2,r.y+2,Math.max(1,r.width-4),Math.max(1,r.height-4),8,8); q.dispose();
                }
            });
            bar.setPreferredSize(bar.getOrientation()==Adjustable.VERTICAL?new Dimension(10,0):new Dimension(0,10));
            bar.setUnitIncrement(24);
        }
        return pane;
    }
    static File chooseImage(Frame owner) {
        FileDialog dialog = new FileDialog(owner, "이미지 선택 · JPG / PNG", FileDialog.LOAD);
        dialog.setMultipleMode(false);
        dialog.setFilenameFilter((dir,name)->imageName(name));
        dialog.setVisible(true);
        File[] files=dialog.getFiles(); dialog.dispose();
        if(files.length==0) return null;
        if(!imageName(files[0].getName())) { JOptionPane.showMessageDialog(owner,"JPG 또는 PNG 파일을 선택하세요."); return null; }
        return files[0];
    }
    private static boolean imageName(String name) { String n=name.toLowerCase(Locale.ROOT); return n.endsWith(".jpg")||n.endsWith(".jpeg")||n.endsWith(".png"); }
    static void launch(Runnable open) {
        JWindow splash=new JWindow();
        JPanel panel=new JPanel(new BorderLayout(0,20)); panel.setBackground(INK); panel.setBorder(BorderFactory.createEmptyBorder(35,42,32,42));
        JLabel brand=new JLabel("FUNDING."); brand.setForeground(Color.WHITE); brand.setFont(new Font(Font.SANS_SERIF,Font.BOLD,42));
        JLabel tagline=new JLabel("아이디어를 현실로, 가능성을 후원으로."); tagline.setForeground(new Color(190,230,221)); tagline.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,16));
        JPanel copy=new JPanel(new GridLayout(2,1,0,8)); copy.setOpaque(false); copy.add(brand); copy.add(tagline); panel.add(copy,BorderLayout.CENTER);
        JPanel bottom=new JPanel(new BorderLayout(0,10)); bottom.setOpaque(false); JLabel label=new JLabel("서비스 화면을 준비하고 있습니다"); label.setForeground(Color.WHITE); bottom.add(label,BorderLayout.NORTH);
        JProgressBar progress=new JProgressBar(); progress.setIndeterminate(true); progress.setPreferredSize(new Dimension(1,5)); progress.setBorderPainted(false); bottom.add(progress,BorderLayout.SOUTH); panel.add(bottom,BorderLayout.SOUTH);
        splash.setContentPane(panel); splash.setSize(520,260); splash.setLocationRelativeTo(null); splash.setVisible(true);
        Timer timer=new Timer(3500,e->{try {open.run();} finally {splash.dispose();}}); timer.setRepeats(false); timer.start();
    }
}
