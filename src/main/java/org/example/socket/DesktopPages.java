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

final class DesktopPages {
    private DesktopPages() {}
    static final String[] TITLES = {
            "프로젝트", "로그인", "프로젝트 등록", "프로젝트 조회", "후원하기", "좋아요",
            "리뷰 작성", "프로젝트 수정", "리워드 등록", "승인 신청", "내 후원 내역",
            "후원자 회원가입", "내 프로젝트 현황", "승인·거절", "전체 펀딩 현황", "마이페이지"
    };
    static final String[][] FIELDS = {
            {},
            {"아이디", "비밀번호"},
            {"제목", "카테고리", "설명", "목표 금액", "시작일 (YYYY-MM-DD)", "종료일 (YYYY-MM-DD)"},
            {"프로젝트 ID 또는 검색 기준", "검색어"},
            {"프로젝트 ID", "리워드 ID", "수량"},
            {"프로젝트 ID"},
            {"프로젝트 ID", "별점 (1–5)", "리뷰 내용"},
            {"프로젝트 ID", "제목", "카테고리", "설명", "목표 금액", "시작일 (YYYY-MM-DD)", "종료일 (YYYY-MM-DD)"},
            {"프로젝트 ID"},
            {"프로젝트 ID"},
            {},
            {"아이디", "비밀번호", "이름", "전화번호"},
            {"프로젝트 ID"},
            {"프로젝트 ID", "처리", "거절 사유"},
            {"프로젝트 ID (전체 조회는 비워두기)"},
            {}
    };

}

