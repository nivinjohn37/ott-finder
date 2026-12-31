package com.ottfinder.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Reads the {@code region} query parameter that the frontend adds to every call. */
@Component
public class RequestCountryFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        RequestCountry.set(request.getParameter("region"));
        try {
            chain.doFilter(request, response);
        } finally {
            RequestCountry.clear();
        }
    }
}
