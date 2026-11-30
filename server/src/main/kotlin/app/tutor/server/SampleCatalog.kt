package app.tutor.server

import app.tutor.core.api.Chapter
import app.tutor.core.api.Concept
import app.tutor.core.api.Passage
import app.tutor.core.learning.Question
import app.tutor.core.learning.QuestionType.MCQ
import app.tutor.core.learning.QuestionType.NUMERIC
import app.tutor.core.learning.QuestionType.SHORT_ANSWER
import app.tutor.core.learning.Skill.CREATIVE_THINKING
import app.tutor.core.learning.Skill.CRITICAL_THINKING
import app.tutor.core.learning.Skill.LOGICAL_REASONING
import app.tutor.core.learning.Skill.MEMORY_RECALL
import app.tutor.core.learning.Skill.NUMERACY
import app.tutor.core.whiteboard.Shape
import app.tutor.core.whiteboard.ShapeType
import app.tutor.core.whiteboard.WhiteboardScene
import app.tutor.core.whiteboard.WhiteboardStep

/**
 * Seed content for the MVP subject (CBSE Class 10 Maths, Quadratic Equations), written for this
 * project. In Phase 1 this moves to Postgres and is managed by the content team in the admin portal.
 */
object SampleCatalog {
    const val CHAPTER_ID = "cbse-10-maths-ch4"

    val chapter = Chapter(
        id = CHAPTER_ID,
        board = "CBSE",
        grade = "Class 10",
        subject = "Maths",
        number = 4,
        title = "Quadratic Equations",
        summary = "What a quadratic equation is, three ways to solve one, how the discriminant tells you the kind of roots, and word problems.",
        concepts = listOf(
            Concept("qe-standard-form", "Standard form", 0.15),
            Concept("qe-factorisation", "Solving by factorisation", 0.25),
            Concept("qe-formula", "Quadratic formula", 0.25),
            Concept("qe-discriminant", "Discriminant and nature of roots", 0.20),
            Concept("qe-word-problems", "Word problems", 0.15),
        ),
    )

    val passages = listOf(
        Passage(
            "p1", CHAPTER_ID, "qe-standard-form", "Standard form",
            "A quadratic equation in one variable \$x\$ is an equation that can be written as \$ax^2 + bx + c = 0\$, " +
                "where \$a, b, c\$ are real numbers and \$a \\neq 0\$. The highest power of \$x\$ is exactly 2. " +
                "To check whether an equation is quadratic, first expand and move every term to one side; " +
                "if the \$x^2\$ terms cancel, it is not quadratic.",
        ),
        Passage(
            "p2", CHAPTER_ID, "qe-factorisation", "Solving by factorisation",
            "To solve \$ax^2 + bx + c = 0\$ by factorisation, split the middle term: find two numbers whose product is \$ac\$ " +
                "and whose sum is \$b\$. Rewrite \$bx\$ using them, group the terms and take out common factors to get " +
                "\$(px + q)(rx + s) = 0\$. A product is zero only when a factor is zero, so \$x = -\\frac{q}{p}\$ or \$x = -\\frac{s}{r}\$. " +
                "Example: \$x^2 - 5x + 6 = 0\$ becomes \$(x - 2)(x - 3) = 0\$, so \$x = 2\$ or \$x = 3\$.",
        ),
        Passage(
            "p3", CHAPTER_ID, "qe-formula", "Quadratic formula",
            "The roots of \$ax^2 + bx + c = 0\$ are \$\$x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}\$\$ " +
                "provided \$b^2 - 4ac \\geq 0\$. The formula comes from completing the square and works for every quadratic, " +
                "including ones that do not factorise neatly.",
        ),
        Passage(
            "p4", CHAPTER_ID, "qe-discriminant", "Discriminant and nature of roots",
            "The discriminant is \$D = b^2 - 4ac\$. If \$D > 0\$ the equation has two distinct real roots. " +
                "If \$D = 0\$ it has two equal real roots, both equal to \$-\\frac{b}{2a}\$. If \$D < 0\$ it has no real roots. " +
                "On a graph, \$y = ax^2 + bx + c\$ is a parabola: \$D > 0\$ means it crosses the x-axis twice, \$D = 0\$ means it " +
                "touches the x-axis once, and D < 0 means it never meets the x-axis.",
            diagram = WhiteboardScene(
                title = "What the discriminant tells you",
                steps = listOf(
                    WhiteboardStep(
                        "Draw the x-axis.",
                        listOf(Shape(ShapeType.ARROW, 5.0, 60.0, x2 = 95.0, y2 = 60.0, color = "muted"), Shape(ShapeType.TEXT, 92.0, 66.0, text = "x")),
                    ),
                    WhiteboardStep(
                        "\$D > 0\$: the parabola cuts the axis at two points, so two real roots.",
                        listOf(
                            Shape(ShapeType.POINT, 20.0, 60.0, color = "good"),
                            Shape(ShapeType.POINT, 40.0, 60.0, color = "good"),
                            Shape(ShapeType.TEXT, 22.0, 20.0, text = "\$D > 0\$", color = "primary"),
                        ),
                    ),
                    WhiteboardStep(
                        "\$D = 0\$: it just touches the axis, so the two roots are equal.",
                        listOf(Shape(ShapeType.POINT, 60.0, 60.0, color = "accent"), Shape(ShapeType.TEXT, 54.0, 20.0, text = "\$D = 0\$", color = "primary")),
                    ),
                    WhiteboardStep(
                        "\$D < 0\$: it stays above the axis, so there are no real roots.",
                        listOf(Shape(ShapeType.CIRCLE, 82.0, 38.0, r = 8.0, color = "bad"), Shape(ShapeType.TEXT, 76.0, 20.0, text = "\$D < 0\$", color = "primary")),
                    ),
                ),
            ),
        ),
        Passage(
            "p5", CHAPTER_ID, "qe-word-problems", "Word problems",
            "To solve a word problem: name the unknown (let the number be \$x\$), translate each sentence into algebra, " +
                "simplify to the form \$ax^2 + bx + c = 0\$, solve, then reject roots that make no sense in the situation, " +
                "such as a negative length or speed.",
        ),
    )

    val questions = listOf(
        Question(
            "q1", "qe-standard-form", MCQ, "Which of these is a quadratic equation?",
            listOf("\$x^2 + 3x = x^2 + 1\$", "\$x(x + 1) = 5\$", "\$2x + 3 = 0\$", "\$x^3 - x = 0\$"), "1", 1,
            listOf(LOGICAL_REASONING, MEMORY_RECALL), "Expand and move everything to one side. Is the highest power exactly 2?",
            listOf("\$x(x + 1) = 5\$ expands to \$x^2 + x - 5 = 0\$.", "The highest power of \$x\$ is 2, so it is quadratic."),
        ),
        Question(
            "q2", "qe-standard-form", MCQ, "Is \$(x - 2)^2 + 1 = 2x - 3\$ a quadratic equation?",
            listOf("Yes", "No"), "0", 2, listOf(LOGICAL_REASONING), "Expand \$(x - 2)^2\$ first.",
            listOf("\$(x - 2)^2 + 1 = x^2 - 4x + 5\$", "\$x^2 - 4x + 5 = 2x - 3\$ gives \$x^2 - 6x + 8 = 0\$.", "The \$x^2\$ term remains, so yes."),
        ),
        Question(
            "q3", "qe-factorisation", NUMERIC, "Solve \$x^2 - 5x + 6 = 0\$. Enter the larger root.", answer = "3", difficulty = 1,
            skills = listOf(NUMERACY), hint = "Find two numbers that multiply to \$6\$ and add to \$-5\$.",
            solutionSteps = listOf("\$-2\$ and \$-3\$ multiply to \$6\$ and add to \$-5\$.", "\$(x - 2)(x - 3) = 0\$, so \$x = 2\$ or \$x = 3\$.", "The larger root is 3."),
        ),
        Question(
            "q4", "qe-factorisation", NUMERIC, "Solve \$2x^2 - x - 6 = 0\$. Enter the smaller root.", answer = "-1.5", difficulty = 2,
            skills = listOf(NUMERACY), hint = "\$ac = -12\$. Which two numbers multiply to \$-12\$ and add to \$-1\$?",
            solutionSteps = listOf("\$-4\$ and \$3\$ multiply to \$-12\$ and add to \$-1\$.", "\$\$2x^2 - 4x + 3x - 6 = 2x(x - 2) + 3(x - 2) = (2x + 3)(x - 2)\$\$", "\$x = 2\$ or \$x = -\\frac{3}{2}\$, so the smaller root is \$-1.5\$."),
        ),
        Question(
            "q5", "qe-formula", MCQ, "Using the quadratic formula, the roots of \$x^2 + 4x + 1 = 0\$ are:",
            listOf("\$-2 \\pm \\sqrt{3}\$", "\$2 \\pm \\sqrt{3}\$", "\$-4 \\pm \\sqrt{3}\$", "\$-2 \\pm \\sqrt{5}\$"), "0", 2, listOf(NUMERACY, MEMORY_RECALL),
            "\$a = 1\$, \$b = 4\$, \$c = 1\$. Work out \$b^2 - 4ac\$ first.",
            listOf("\$D = 16 - 4 = 12\$, and \$\\sqrt{12} = 2\\sqrt{3}\$.", "\$\$x = \\frac{-4 \\pm 2\\sqrt{3}}{2} = -2 \\pm \\sqrt{3}\$\$"),
        ),
        Question(
            "q6", "qe-formula", NUMERIC, "Solve \$3x^2 - 5x + 2 = 0\$ with the quadratic formula. Enter the larger root.", answer = "1", difficulty = 3,
            skills = listOf(NUMERACY), hint = "\$D = 25 - 24\$.",
            solutionSteps = listOf("\$D = (-5)^2 - 4(3)(2) = 1\$.", "\$x = \\frac{5 \\pm 1}{6}\$, so \$x = 1\$ or \$x = \\frac{2}{3}\$.", "The larger root is 1."),
        ),
        Question(
            "q7", "qe-discriminant", NUMERIC, "Find the discriminant of \$2x^2 - 4x + 3 = 0\$.", answer = "-8", difficulty = 1,
            skills = listOf(NUMERACY, MEMORY_RECALL), hint = "\$D = b^2 - 4ac\$ with \$a = 2\$, \$b = -4\$, \$c = 3\$.",
            solutionSteps = listOf("\$D = (-4)^2 - 4(2)(3) = 16 - 24 = -8\$."),
        ),
        Question(
            "q8", "qe-discriminant", MCQ, "What is the nature of the roots of \$2x^2 - 6x + 3 = 0\$?",
            listOf("Two distinct real roots", "Two equal real roots", "No real roots"), "0", 2,
            listOf(CRITICAL_THINKING, NUMERACY), "Compute \$D\$ and compare it with \$0\$.",
            listOf("\$D = 36 - 24 = 12\$.", "\$D > 0\$, so there are two distinct real roots."),
        ),
        Question(
            "q9", "qe-discriminant", NUMERIC, "For what non-zero value of \$k\$ does \$kx(x - 2) + 6 = 0\$ have two equal roots?", answer = "6", difficulty = 4,
            skills = listOf(CRITICAL_THINKING, NUMERACY), hint = "Write it as \$kx^2 - 2kx + 6 = 0\$ and set \$D = 0\$.",
            solutionSteps = listOf("\$kx^2 - 2kx + 6 = 0\$, so \$D = 4k^2 - 24k\$.", "\$4k(k - 6) = 0\$ gives \$k = 0\$ or \$k = 6\$.", "\$k = 0\$ makes it not quadratic, so \$k = 6\$."),
        ),
        Question(
            "q10", "qe-word-problems", NUMERIC, "The product of two consecutive positive integers is 306. Enter the smaller integer.", answer = "17", difficulty = 3,
            skills = listOf(LOGICAL_REASONING, NUMERACY), hint = "Let the integers be \$x\$ and \$x + 1\$.",
            solutionSteps = listOf("\$x(x + 1) = 306\$ gives \$x^2 + x - 306 = 0\$.", "\$(x + 18)(x - 17) = 0\$.", "\$x\$ must be positive, so \$x = 17\$."),
        ),
        Question(
            "q11", "qe-word-problems", NUMERIC, "The altitude of a right triangle is 7 cm less than its base. The hypotenuse is 13 cm. Find the base in cm.", answer = "12", difficulty = 4,
            skills = listOf(LOGICAL_REASONING, CRITICAL_THINKING), hint = "Use Pythagoras: \$\\text{base}^2 + \\text{altitude}^2 = 13^2\$.",
            solutionSteps = listOf("\$b^2 + (b - 7)^2 = 169\$.", "\$2b^2 - 14b - 120 = 0\$, so \$b^2 - 7b - 60 = 0\$.", "\$(b - 12)(b + 5) = 0\$, and length is positive, so \$b = 12\$."),
        ),
        Question(
            "q12", "qe-word-problems", NUMERIC, "A train travels 360 km at a uniform speed. If the speed had been 5 km/h more, it would have taken 1 hour less. Find its speed in km/h.", answer = "40", difficulty = 5,
            skills = listOf(LOGICAL_REASONING, CRITICAL_THINKING, NUMERACY), hint = "\$\\text{time} = \\frac{\\text{distance}}{\\text{speed}}\$. Write \$\\frac{360}{v} - \\frac{360}{v + 5} = 1\$.",
            solutionSteps = listOf("\$\$\\frac{360}{v} - \\frac{360}{v + 5} = 1 \\Rightarrow 1800 = v(v + 5)\$\$", "\$v^2 + 5v - 1800 = 0\$, so \$(v + 45)(v - 40) = 0\$.", "Speed is positive, so \$v = 40\$ km/h."),
        ),
        Question(
            "q13", "qe-factorisation", SHORT_ANSWER, "Make up a quadratic equation whose roots are \$2\$ and \$-3\$, and explain how you built it.",
            answer = "\$(x - 2)(x + 3) = 0\$, which expands to \$x^2 + x - 6 = 0\$. Each root \$r\$ gives a factor \$(x - r)\$.", difficulty = 3,
            skills = listOf(CREATIVE_THINKING, LOGICAL_REASONING), hint = "If \$x = 2\$ is a root, which factor must be zero?",
            solutionSteps = listOf("A root \$r\$ means \$(x - r)\$ is a factor.", "\$(x - 2)(x + 3) = 0\$.", "Expanded: \$x^2 + x - 6 = 0\$."),
        ),
    )

    fun conceptName(id: String) = chapter.concepts.firstOrNull { it.id == id }?.name ?: id
}
