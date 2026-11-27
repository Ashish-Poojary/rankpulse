package com.demo.ranktracker;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Web MVC controller for the rank tracker dashboard and keyword/competitor actions.
 */
@Controller
public class RankController {

    private final RankService rankService;

    public RankController(RankService rankService) {
        this.rankService = rankService;
    }

    @GetMapping("/")
    public String dashboard(@RequestParam(required = false) String domain, Model model) {
        RankService.DashboardData data = rankService.buildDashboard(domain);
        model.addAttribute("domain", data.activeDomain());
        model.addAttribute("allDomains", data.allDomains());
        model.addAttribute("rows", data.rows());
        model.addAttribute("competitors", data.competitors());
        model.addAttribute("days", data.days());
        model.addAttribute("lines", data.lines());
        model.addAttribute("country", data.country());
        model.addAttribute("device", data.device());
        return "dashboard";
    }

    @PostMapping("/keywords")
    public String addKeyword(
            @RequestParam(required = false) String domain,
            @RequestParam String keyword,
            @RequestParam(required = false) String competitors,
            RedirectAttributes redirect) {
        String targetDomain = normalizeOrFallback(domain);
        try {
            targetDomain = rankService.trackKeyword(domain, keyword, competitors);
        } catch (IllegalArgumentException | SearchApiException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        } catch (Exception ex) {
            redirect.addFlashAttribute("error", "Could not track keyword: " + ex.getMessage());
        }
        redirect.addAttribute("domain", targetDomain);
        return "redirect:/";
    }

    @PostMapping("/keywords/delete")
    public String deleteKeyword(
            @RequestParam String domain,
            @RequestParam String keyword,
            RedirectAttributes redirect) {
        String targetDomain = rankService.deleteKeyword(domain, keyword);
        redirect.addAttribute("domain", targetDomain);
        return "redirect:/";
    }

    @PostMapping("/competitors")
    public String addCompetitor(
            @RequestParam String ownerDomain,
            @RequestParam String competitorDomain,
            RedirectAttributes redirect) {
        String targetDomain = normalizeOrFallback(ownerDomain);
        try {
            targetDomain = rankService.addCompetitor(ownerDomain, competitorDomain);
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        redirect.addAttribute("domain", targetDomain);
        return "redirect:/";
    }

    @PostMapping("/competitors/delete")
    public String deleteCompetitor(
            @RequestParam String ownerDomain,
            @RequestParam String competitorDomain,
            RedirectAttributes redirect) {
        String targetDomain = rankService.deleteCompetitor(ownerDomain, competitorDomain);
        redirect.addAttribute("domain", targetDomain);
        return "redirect:/";
    }

    private String normalizeOrFallback(String domain) {
        String normalized = DomainNormalizer.normalizeDomain(domain);
        return normalized.isEmpty() ? rankService.getDefaultDomain() : normalized;
    }
}
