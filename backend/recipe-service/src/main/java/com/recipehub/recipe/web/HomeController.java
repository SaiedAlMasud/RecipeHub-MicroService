package com.recipehub.recipe.web;

import java.util.List;

import com.recipehub.recipe.dto.CategoryResponse;
import com.recipehub.recipe.dto.HomeResponse;
import com.recipehub.recipe.service.RecipeService;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class HomeController {

    private final RecipeService recipeService;

    public HomeController(RecipeService recipeService) {
        this.recipeService = recipeService;
    }

    @GetMapping(path = "/home", produces = MediaType.APPLICATION_JSON_VALUE)
    public HomeResponse home() {
        return recipeService.home();
    }

    @GetMapping(path = "/categories", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<CategoryResponse> categories() {
        return recipeService.categories();
    }
}
