package org.example.socket;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.awt.event.ActionListener;
import java.io.*;
import java.net.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

final class DesktopWidgets {
    private static final Color INK = ModernUi.INK, ACCENT = ModernUi.ACCENT, SURFACE = ModernUi.SURFACE;
    private DesktopWidgets() {}
    static final class ProjectGrid extends JPanel implements Scrollable {
        public Dimension getPreferredScrollableViewportSize(){return new Dimension(1000,500);}
        public int getScrollableUnitIncrement(Rectangle r,int o,int d){return 24;}
        public int getScrollableBlockIncrement(Rectangle r,int o,int d){return Math.max(24,r.height-24);}
        public boolean getScrollableTracksViewportWidth(){return true;}
        public boolean getScrollableTracksViewportHeight(){return false;}
    }
    static void paintButton(Graphics g, AbstractButton b, boolean primary) {
        Graphics2D q=(Graphics2D)g.create();
        q.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        boolean selected=b.isSelected() || Boolean.TRUE.equals(b.getClientProperty("navActive"));
        boolean dark=primary;
        Color fill=dark ? ACCENT : SURFACE;
        if(b.getModel().isRollover()) fill=dark?new Color(0,98,85):new Color(232,233,235);
        if(b.getModel().isPressed()) fill=dark?new Color(0,82,72):new Color(218,220,223);
        if(selected && !primary) fill=b.getModel().isPressed()?new Color(185,222,211):b.getModel().isRollover()?new Color(202,234,224):ModernUi.SELECTED_BACKGROUND;
        if(!b.isEnabled()) fill=ModernUi.PALE_GRAY;
        q.setColor(fill); q.fillRoundRect(0,0,b.getWidth(),b.getHeight(),14,14);
        if(b.hasFocus()){q.setColor(new Color(130,130,130));q.drawRoundRect(1,1,b.getWidth()-3,b.getHeight()-3,14,14);}
        q.dispose();
    }
    static void setupButton(AbstractButton b){
        b.setForeground(INK); b.setOpaque(false); b.setContentAreaFilled(false); b.setBorderPainted(false);
        b.setFocusPainted(false); b.setRolloverEnabled(true);
        b.setBorder(BorderFactory.createEmptyBorder(10,16,10,16));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }
    static final class FlatButton extends JButton {
        FlatButton(){this("");}
        FlatButton(String text){super(text);setupButton(this);}
        @Override protected void paintComponent(Graphics g){
            boolean dark=Boolean.TRUE.equals(getClientProperty("primary"));
            paintButton(g,this,dark); super.paintComponent(g);
        }
    }
    static final class FlatToggle extends JToggleButton {
        FlatToggle(String text){super(text);setupButton(this);addItemListener(e->setForeground(isSelected()?ModernUi.SELECTED_FOREGROUND:INK));}
        @Override protected void paintComponent(Graphics g){paintButton(g,this,false);super.paintComponent(g);}
    }
    static void primary(JButton button) {
        button.putClientProperty("primary",true); button.setForeground(Color.WHITE);
        button.setFont(button.getFont().deriveFont(Font.BOLD));
    }

}

